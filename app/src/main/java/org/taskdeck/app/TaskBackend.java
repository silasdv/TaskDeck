package org.taskdeck.app;

import android.app.ActivityManager;
import android.app.TaskInfo;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import org.json.*;
import java.lang.reflect.*;
import java.util.*;

/** Runs only as a Shizuku UserService, with shell/root identity. No arbitrary command endpoint. */
// Shizuku documents unrestricted non-SDK access in UserService, not in the normal app process.
// Firmware API availability remains runtime-checked and errors are returned to the UI.
@android.annotation.SuppressLint({"BlockedPrivateApi","PrivateApi"})
public class TaskBackend extends ITaskBackend.Stub {
    private final Context context;
    private volatile Set<String> userProtected=Collections.emptySet();
    private volatile Set<String> unlockedLaunchers=Collections.emptySet();
    public TaskBackend(Context context) { this.context=context; }
    private Object manager() throws Exception { return Class.forName("android.app.ActivityTaskManager").getDeclaredMethod("getService").invoke(null); }
    private Object call(Object receiver,String name,Class<?>[] types,Object... args) throws Exception {
        Method method=receiver.getClass().getMethod(name,types); method.setAccessible(true); return method.invoke(receiver,args);
    }
    private void enforceIdentity(){
        if(android.os.Process.myUid()!=0&&android.os.Process.myUid()!=2000) throw new SecurityException("Task backend must run as Shizuku shell/root, not the normal app process.");
    }
    @SuppressWarnings("unchecked") private List<TaskInfo> tasks() throws Exception {
        enforceIdentity();
        Object slice=call(manager(),"getRecentTasks",new Class[]{int.class,int.class,int.class},100,0,user());
        List<TaskInfo> result=new ArrayList<>((List<TaskInfo>)call(slice,"getList",new Class[]{}));
        Set<Integer> ids=new HashSet<>(); for(TaskInfo task:result) ids.add(task.taskId);
        // Recent-only queries omit HOME and activities explicitly excluded from recents.
        try { for(TaskInfo task:runningTasks()) if(task.getClass().getField("userId").getInt(task)==user()&&ids.add(task.taskId)) result.add(task); } catch(Exception unsupported){}
        return result;
    }
    @SuppressWarnings("unchecked") private List<ActivityManager.RunningTaskInfo> runningTasks() throws Exception {
        Object manager=manager();
        try { return (List<ActivityManager.RunningTaskInfo>)call(manager,"getTasks",new Class[]{int.class,boolean.class,boolean.class},100,false,false); }
        catch(NoSuchMethodException newer){ return (List<ActivityManager.RunningTaskInfo>)call(manager,"getTasks",new Class[]{int.class,boolean.class,boolean.class,int.class},100,false,false,-1); }
    }
    @SuppressWarnings("unchecked") private Set<String> runningPackages() throws Exception {
        Object am=Class.forName("android.app.ActivityManager").getDeclaredMethod("getService").invoke(null);
        List<ActivityManager.RunningAppProcessInfo> processes=(List<ActivityManager.RunningAppProcessInfo>)call(am,"getRunningAppProcesses",new Class[]{});
        Set<String> result=new HashSet<>(); if(processes!=null) for(ActivityManager.RunningAppProcessInfo process:processes) if(process.uid/100000==user()&&process.pkgList!=null) result.addAll(Arrays.asList(process.pkgList)); return result;
    }
    // Identification/protection metadata only: installed packages are never task cards by themselves.
    private Set<String> launcherPackages(String home){
        Set<String> result=new HashSet<>(); if(!home.isEmpty()) result.add(home);
        for(ResolveInfo info:context.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0)) if(info.activityInfo!=null) result.add(info.activityInfo.packageName);
        for(ResolveInfo info:context.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)) if(info.activityInfo!=null){
            String label=info.loadLabel(context.getPackageManager()).toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z]","");
            if(label.contains("wavelauncher")||info.activityInfo.packageName.equals("com.wavelauncher")) result.add(info.activityInfo.packageName);
        } return result;
    }
    /** Hidden TaskInfo.displayId; -1 when Android does not report one (for example a task that is no longer running). */
    /** Hidden TaskInfo.lastActiveTime; equal fallbacks keep the recents order (the sort is stable). */
    private static long lastActive(TaskInfo task){
        try { return task.getClass().getField("lastActiveTime").getLong(task); } catch(ReflectiveOperationException unavailable){ return 0; }
    }
    private static int displayOf(TaskInfo task){
        try { return task.getClass().getField("displayId").getInt(task); } catch(ReflectiveOperationException unavailable){ return -1; }
    }
    /** Front-to-back position of each task on its display (0 = front), from the hidden per-display root task list; empty when unavailable. */
    private Map<Integer,Integer> layers(){
        Map<Integer,Integer> layers=new HashMap<>();
        try {
            Object manager=manager(); android.hardware.display.DisplayManager displays=context.getSystemService(android.hardware.display.DisplayManager.class);
            if(displays==null) return layers;
            for(android.view.Display display:displays.getDisplays()){
                Object roots;
                try { roots=call(manager,"getAllRootTaskInfosOnDisplay",new Class[]{int.class},display.getDisplayId()); }
                catch(NoSuchMethodException olderAndroid){ roots=call(manager,"getAllStackInfosOnDisplay",new Class[]{int.class},display.getDisplayId()); }
                if(!(roots instanceof List)) continue; int layer=0;
                for(Object root:(List<?>)roots){
                    int[] ids; try { ids=(int[])root.getClass().getField("childTaskIds").get(root); } catch(NoSuchFieldException older){ ids=(int[])root.getClass().getField("taskIds").get(root); }
                    if(ids!=null) for(int id:ids) layers.putIfAbsent(id,layer++);
                }
            }
        } catch(Exception unavailable){ layers.clear(); }
        return layers;
    }
    private int user() throws Exception { return (Integer)call(UserHandle.getUserHandleForUid(context.getApplicationInfo().uid),"getIdentifier",new Class[]{}); }
    private String home() {
        ResolveInfo info=context.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
        return info==null || info.activityInfo==null ? "" : info.activityInfo.packageName;
    }
    private Set<String> inputMethods() {
        Set<String> packages=new HashSet<>();
        for(ResolveInfo info:context.getPackageManager().queryIntentServices(new Intent("android.view.InputMethod"),0)) if(info.serviceInfo!=null) packages.add(info.serviceInfo.packageName);
        return packages;
    }
    private Set<String> protectedPackages(){
        Set<String> result=inputMethods();
        Set<String> requiredKeyboards=new HashSet<>(result);
        if(result.isEmpty()) result.add("!input-method-discovery-unavailable");
        result.addAll(requiredKeyboards);
        return result;
    }
    private String packageOf(TaskInfo task) {
        ComponentName component=task.baseActivity!=null ? task.baseActivity : task.baseIntent==null ? null : task.baseIntent.getComponent();
        return component==null ? "" : component.getPackageName();
    }
    private ApplicationInfo app(String name) throws Exception { return context.getPackageManager().getApplicationInfo(name,0); }
    private boolean removable(TaskInfo task,String home,Set<String> protectedPackages) throws Exception {
        String name=packageOf(task);
        int taskUser=task.getClass().getField("userId").getInt(task);
        // Protect every discovered IME; avoid ContentResolver, which is unsupported in UserService.
        return !protectedPackages.contains("!input-method-discovery-unavailable") && !home.isEmpty() && TaskPolicy.canRemove(name,false,taskUser,user(),"","",protectedPackages);
    }
    private boolean displayExists(int id){
        android.hardware.display.DisplayManager displays=context.getSystemService(android.hardware.display.DisplayManager.class);
        if(displays!=null) for(android.view.Display display:displays.getDisplays()) if(display.getDisplayId()==id) return true;
        return false;
    }
    private TaskInfo find(int id,String expected) throws Exception {
        for(TaskInfo task:tasks()) if(task.taskId==id && packageOf(task).equals(expected)) return task;
        throw new IllegalStateException("Task changed or is no longer available. Refresh and try again.");
    }
    private String error(Exception exception) {
        Throwable cause=exception; while(cause.getCause()!=null) cause=cause.getCause();
        return new JSONObject(Collections.singletonMap("error",cause.getClass().getSimpleName()+": "+String.valueOf(cause.getMessage()))).toString();
    }
    private static final class Ram {
        long kb; int processes,missing; boolean shared;
    }
    @SuppressWarnings("unchecked") private Map<String,Ram> appMemory(Set<String> names) throws Exception {
        Object am=Class.forName("android.app.ActivityManager").getDeclaredMethod("getService").invoke(null);
        List<ActivityManager.RunningAppProcessInfo> running=(List<ActivityManager.RunningAppProcessInfo>)call(am,"getRunningAppProcesses",new Class[]{});
        if(running==null) throw new IllegalStateException("Process information unavailable");
        List<ActivityManager.RunningAppProcessInfo> relevant=new ArrayList<>(); Set<Integer> seen=new HashSet<>();
        for(ActivityManager.RunningAppProcessInfo process:running){
            if(process.pkgList==null || process.uid/100000!=user()) continue;
            for(String name:process.pkgList) if(names.contains(name) && seen.add(process.pid)){ relevant.add(process); break; }
        }
        Map<String,Ram> result=new HashMap<>(); for(String name:names) result.put(name,new Ram());
        if(relevant.isEmpty()) return result;
        int[] pids=new int[relevant.size()]; for(int i=0;i<pids.length;i++) pids[i]=relevant.get(i).pid;
        Debug.MemoryInfo[] samples=(Debug.MemoryInfo[])call(am,"getProcessMemoryInfo",new Class[]{int[].class},(Object)pids);
        for(int i=0;i<relevant.size();i++){
            ActivityManager.RunningAppProcessInfo process=relevant.get(i);
            int pss=samples!=null && i<samples.length && samples[i]!=null?samples[i].getTotalPss():0;
            for(String name:new HashSet<>(Arrays.asList(process.pkgList))){
                Ram ram=result.get(name); if(ram==null) continue;
                ram.processes++; ram.shared|=process.pkgList.length>1;
                if(pss>0) ram.kb+=pss; else ram.missing++;
            }
        }
        return result;
    }
    private JSONObject previousTask(List<TaskInfo> recent,String home){
        try {
            for(Object item:runningTasks()){
                ActivityManager.RunningTaskInfo task=(ActivityManager.RunningTaskInfo)item;
                ComponentName component=task.baseActivity; if(component==null||component.getPackageName().equals(context.getPackageName())) continue;
                if(task.getClass().getField("userId").getInt(task)!=user()) continue;
                String name=component.getPackageName();
                // Only return an identifiable recent task or HOME. Other surfaces are not guessed.
                if(name.equals(home)) return new JSONObject().put("home",true).put("package",name).put("id",task.taskId);
                for(TaskInfo candidate:recent) if(candidate.taskId==task.taskId) return new JSONObject().put("id",task.taskId).put("package",name);
            }
        } catch(Exception unavailable){ /* Firmware variation: fall back to recent order. */ }
        for(TaskInfo task:recent) if(!packageOf(task).equals(context.getPackageName())&&!packageOf(task).isEmpty()){
            try { return new JSONObject().put("id",task.taskId).put("package",packageOf(task)).put("fallback",true); } catch(JSONException ignored){}
        } return null;
    }
    private JSONObject memoryFields(JSONObject row,Ram sample) throws JSONException {
        String state=sample==null?"unavailable":sample.processes==0?"not-reported":sample.missing>0?"partial":sample.shared?"shared":"sampled";
        long pss=sample==null||sample.processes==0||sample.missing>0?-1:sample.kb;
        return row.put("pssKb",pss).put("memoryState",state);
    }
    @Override public synchronized String readTasks(){
        try {
            JSONArray rows=new JSONArray(); List<TaskInfo> recent=tasks(); String home=home(); Map<Integer,Integer> layers=layers();
            Set<String> protectedApps=protectedPackages(),launchers=launcherPackages(home); int rank=0;
            // Android reorders the recents list only for the main display, but updates lastActiveTime on every display, so rank by that.
            List<TaskInfo> byRecency=new ArrayList<>(recent); byRecency.sort((a,b)->Long.compare(lastActive(b),lastActive(a)));
            for(TaskInfo task:byRecency){
                String name=packageOf(task); if(name.isEmpty()||name.equals(context.getPackageName())) continue;
                ApplicationInfo info; try { info=app(name); } catch(PackageManager.NameNotFoundException ignored){ continue; }
                boolean launcher=launchers.contains(name),mandatory=!removable(task,home,protectedApps),manual=userProtected.contains(name);
                String label=context.getPackageManager().getApplicationLabel(info).toString();
                String window=task.taskDescription==null?"":String.valueOf(task.taskDescription.getLabel()); if(window.equals("null")||window.isEmpty()) window="Window "+task.taskId;
                rows.put(new JSONObject().put("id",task.taskId).put("package",name).put("label",label).put("windowLabel",window)
                    .put("recentRank",rank++).put("removable",!mandatory&&!manual).put("mandatoryProtected",mandatory)
                    .put("userProtected",manual).put("launcher",launcher).put("home",name.equals(home)).put("pssKb",-1).put("memoryState","loading")
                    .put("displayId",displayOf(task)).put("running",task.isRunning).put("layer",layers.getOrDefault(task.taskId,-1)));
            }
            String warning=home.isEmpty()?"HOME discovery unavailable":protectedApps.contains("!input-method-discovery-unavailable")?"Keyboard discovery unavailable":"";
            return new JSONObject().put("uid",android.os.Process.myUid()).put("sdk",Build.VERSION.SDK_INT).put("backendVersion",14).put("tasks",rows)
                .put("protectionWarning",warning).put("previousTask",previousTask(recent,home)).toString();
        } catch(Exception failure){ return error(failure); }
    }
    /** PSS is intentionally a separate, non-synchronized IPC operation. */
    @Override public String readMemory(){
        try {
            enforceIdentity(); Set<String> running=runningPackages(),names=new HashSet<>(running),listed=new HashSet<>(),visible=new HashSet<>();
            String home=home(); Set<String> protectedApps=protectedPackages(),launchers=launcherPackages(home);
            for(TaskInfo task:tasks()){ String name=packageOf(task); listed.add(name); if(removable(task,home,protectedApps)||launchers.contains(name)) visible.add(name); } names.addAll(listed);
            Map<String,Ram> samples=appMemory(names); JSONArray rows=new JSONArray(),background=new JSONArray();
            for(String name:new TreeSet<>(names)){
                if(name.isEmpty()||name.equals(context.getPackageName())) continue;
                JSONObject sample=memoryFields(new JSONObject().put("package",name),samples.get(name)); rows.put(sample);
                if(!visible.contains(name)&&(listed.contains(name)||running.contains(name))) try {
                    sample=new JSONObject(sample.toString()).put("label",context.getPackageManager().getApplicationLabel(app(name)).toString())
                        .put("reason",listed.contains(name)?"Protected task":protectedApps.contains(name)?"Protected service":"No dismissible task"); background.put(sample);
                } catch(Exception unavailable){}
            }
            return new JSONObject().put("samples",rows).put("backgroundApps",background).toString();
        } catch(Exception failure){ return error(failure); }
    }
    @Override public synchronized String openTask(int id,String expected) { return openTaskOn(id,expected,-1); }
    /** A task that is no longer running restarts on displayId (the screen it was last seen on); running tasks keep their own display. */
    @Override public synchronized String openTaskOn(int id,String expected,int displayId) {
        try {
            TaskInfo task=find(id,expected); Bundle options=null;
            if(displayId>=0 && !task.isRunning){
                if(!displayExists(displayId)) throw new IllegalArgumentException("Display "+displayId+" is not connected.");
                options=android.app.ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle();
            }
            Object result=call(manager(),"startActivityFromRecents",new Class[]{int.class,Bundle.class},id,options);
            if(!(result instanceof Integer) || (((Integer)result)!=0 && ((Integer)result)!=2 && ((Integer)result)!=3)) throw new IllegalStateException("Android did not confirm task start: "+result);
            // A stopped task is restarted as the app that last launched it. When that app is in the background, Android blocks the start but still reports success, so check the task actually came back.
            if(!task.isRunning && !started(id)) return "{\"error\":\"Android did not reopen this task.\",\"notStarted\":true}";
            return "{}";
        } catch(Exception e) { return error(e); }
    }
    private boolean started(int id) throws Exception {
        long deadline=SystemClock.uptimeMillis()+400;
        while(true){
            for(TaskInfo task:tasks()) if(task.taskId==id && (task.isRunning||task.numActivities>0)) return true;
            if(SystemClock.uptimeMillis()>=deadline) return false;
            SystemClock.sleep(50);
        }
    }
    /** Moves a task to another connected display (Android brings it to the front there). HOME tasks stay where the system put them. */
    @Override public synchronized String moveTask(int id,String expected,int displayId) {
        try {
            TaskInfo task=find(id,expected);
            if(!displayExists(displayId)) throw new IllegalArgumentException("Display "+displayId+" is not connected.");
            if(expected.equals(home())) throw new SecurityException("HOME launchers cannot be moved.");
            if(displayOf(task)==displayId) return "{}";
            Object manager=manager();
            try { call(manager,"moveRootTaskToDisplay",new Class[]{int.class,int.class},id,displayId); }
            catch(NoSuchMethodException olderAndroid){ call(manager,"moveStackToDisplay",new Class[]{int.class,int.class},id,displayId); }
            return "{}";
        } catch(Exception e) { return error(e); }
    }
    @Override public synchronized String removeTask(int id,String expected) {
        try {
            TaskInfo task=find(id,expected);
            if(userProtected.contains(expected) || !removable(task,home(),protectedPackages())) throw new SecurityException("Protected task: removal is disabled.");
            boolean removed=(Boolean)call(manager(),"removeTask",new Class[]{int.class},id);
            if(!removed) throw new IllegalStateException("Android did not remove this task.");
            long deadline=SystemClock.uptimeMillis()+650;
            while(true){
                boolean present=false; for(TaskInfo remaining:tasks()) if(remaining.taskId==id) present=true;
                if(!present) return "{\"verified\":true}";
                if(SystemClock.uptimeMillis()>=deadline) return "{\"verified\":false,\"warning\":\"Task removal requested, but Android still reports it\"}";
                SystemClock.sleep(65);
            }
        } catch(Exception e) { return error(e); }
    }
    @Override public synchronized void setProtectedPackages(String[] packages){
        Set<String> next=new HashSet<>(); if(packages!=null) for(String name:packages) if(name!=null && name.matches("[A-Za-z0-9_.]+")) next.add(name);
        userProtected=next;
    }
    @Override public synchronized void setUnlockedLaunchers(String[] packages){
        Set<String> next=new HashSet<>(); if(packages!=null) for(String name:packages) if(name!=null&&name.matches("[A-Za-z0-9_.]+")) next.add(name); unlockedLaunchers=next;
    }
    @Override public synchronized String stopLauncher(String expected,boolean forRestart){
        try {
            // Establish shell/root identity before using any privileged operation.
            enforceIdentity();
            if(!launcherPackages(home()).contains(expected)) throw new SecurityException("Not an installed HOME launcher or recognized Wave frontend");
            Set<String> keyboards=inputMethods();
            if(keyboards.isEmpty()||!TaskPolicy.canRemove(expected,false,user(),user(),"","",keyboards)) throw new SecurityException("Required service protection");
            if(!forRestart&&userProtected.contains(expected)) throw new SecurityException("Launcher is locked");
            Set<Integer> originalTasks=new HashSet<>(); for(TaskInfo task:tasks()) if(expected.equals(packageOf(task))) originalTasks.add(task.taskId);
            Set<Integer> before; try { before=launcherPids(expected); } catch(Exception unavailable){ before=null; }
            Object am=Class.forName("android.app.ActivityManager").getDeclaredMethod("getService").invoke(null);
            call(am,"forceStopPackage",new Class[]{String.class,int.class},expected,user());
            String removalError="";
            for(TaskInfo task:tasks()) if(originalTasks.contains(task.taskId)&&expected.equals(packageOf(task))){
                try { call(manager(),"removeTask",new Class[]{int.class},task.taskId); } catch(Exception failure){ removalError=" · task removal: "+failure.getClass().getSimpleName(); }
            }
            JSONObject result=new JSONObject().put("requested",true);
            if(before==null) return result.put("verified",false).put("warning","Stop requested; original PID sample unavailable").toString();
            result.put("previousPids",new JSONArray(before)); long deadline=SystemClock.uptimeMillis()+1400;
            while(true){
                Set<Integer> after=launcherPids(expected);
                boolean remains=false; for(TaskInfo task:tasks()) if(originalTasks.contains(task.taskId)&&expected.equals(packageOf(task))) remains=true;
                if(ProcessVerification.launcherClosed(before,after,remains)) return result.put("verified",true).put("reopened",!after.isEmpty()).toString();
                if(SystemClock.uptimeMillis()>=deadline) return result.put("verified",false).put("warning",(ProcessVerification.stopped(before,after)?"Launcher stopped, but its original task is still reported":"Old launcher process is still present")+removalError).toString();
                SystemClock.sleep(80);
            }
        } catch(Exception failure){ return error(failure); }
    }
    @SuppressWarnings("unchecked") private Set<Integer> launcherPids(String expected) throws Exception {
        int uid=app(expected).uid; Object am=Class.forName("android.app.ActivityManager").getDeclaredMethod("getService").invoke(null);
        List<ActivityManager.RunningAppProcessInfo> processes=(List<ActivityManager.RunningAppProcessInfo>)call(am,"getRunningAppProcesses",new Class[]{});
        if(processes==null) throw new IllegalStateException("Process sample unavailable");
        Set<Integer> result=new HashSet<>();
        for(ActivityManager.RunningAppProcessInfo process:processes) if(process.uid==uid){
            boolean match=process.pkgList!=null&&Arrays.asList(process.pkgList).contains(expected);
            if(match||expected.equals(process.processName)||process.processName!=null&&process.processName.startsWith(expected+":")) result.add(process.pid);
        } return result;
    }
    @Override public String verifyLauncherRestart(String expected,int[] previous){
        try {
            enforceIdentity(); if(!launcherPackages(home()).contains(expected)) throw new SecurityException("Not a launcher");
            if(previous==null) return new JSONObject().put("verified",false).put("warning","Original PID sample unavailable; restart not proven").toString();
            Set<Integer> before=new HashSet<>(); for(int pid:previous) before.add(pid); long deadline=SystemClock.uptimeMillis()+2500;
            while(true){
                Set<Integer> after=launcherPids(expected);
                if(ProcessVerification.restarted(before,after)) return new JSONObject().put("verified",true).put("newPids",new JSONArray(after)).toString();
                if(SystemClock.uptimeMillis()>=deadline) return new JSONObject().put("verified",false).put("warning","A new launcher process could not be confirmed").toString();
                SystemClock.sleep(100);
            }
        } catch(Exception failure){ return error(failure); }
    }
    @Override public synchronized String switchPreviousTask(){
        try {
            enforceIdentity(); List<? extends TaskInfo> ordered; try { ordered=runningTasks(); } catch(Exception unavailable){ ordered=tasks(); }
            String current=null;
            for(TaskInfo task:ordered){
                if(task.getClass().getField("userId").getInt(task)!=user()) continue;
                String name=packageOf(task); if(name.isEmpty()||name.equals(context.getPackageName())||name.equals("android")||name.equals("com.android.systemui")) continue;
                if(current==null){ current=name; continue; } if(current.equals(name)) continue;
                if(name.equals(home())) return new JSONObject().put("home",true).put("package",name).toString();
                JSONObject opened=new JSONObject(openTask(task.taskId,name)); if(opened.has("error")) return opened.toString();
                return opened.put("switched",true).put("package",name).toString();
            } throw new IllegalStateException("No second app is available to switch to");
        } catch(Exception failure){ return error(failure); }
    }
    @Override public void destroy() { System.exit(0); }
}
