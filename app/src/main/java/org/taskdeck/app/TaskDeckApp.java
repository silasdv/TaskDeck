package org.taskdeck.app;

import android.app.Application;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import rikka.shizuku.Shizuku;
import java.util.concurrent.*;
import org.json.*;
import java.util.function.Consumer;

public class TaskDeckApp extends Application {
    public static volatile boolean recordingShortcut;
    public volatile ITaskBackend backend;
    public volatile String status="Start Shizuku, then connect.";
    public Runnable changed;
    public volatile ExecutorService worker=Executors.newSingleThreadExecutor();
    public final ExecutorService memoryWorker=new ThreadPoolExecutor(0,2,30,TimeUnit.SECONDS,new SynchronousQueue<>());
    public volatile JSONObject lastOperation;
    public volatile String lastFeedbackDelivery="Not tested";
    private int recoveryAttempts;
    private final java.util.concurrent.atomic.AtomicInteger pendingRequests=new java.util.concurrent.atomic.AtomicInteger();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final IBinder recordingOwner=new Binder();
    private final SharedPreferences.OnSharedPreferenceChangeListener shortcutSettingsListener=(prefs,key)->{
        if(HotkeyStateProvider.isShortcutPreference(key)) publishShortcutSettings(prefs);
    };
    private ResultReceiver pendingQuickSwap;
    private boolean binding,pendingPermissionRequest;
    private int connectionGeneration;
    private final Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName("org.taskdeck.app",TaskBackend.class.getName()))
        .daemon(false).processNameSuffix("tasks").debuggable(false).version(14);
    private int pendingRamCount;
    private long ramBefore;
    public volatile String lastMemoryMessage="";
    private final Runnable memoryReport=()->{
        int count=pendingRamCount; pendingRamCount=0;
        if(count<=0||!getSharedPreferences("settings",MODE_PRIVATE).getBoolean("ramNotifications",true)) return;
        android.app.ActivityManager.MemoryInfo info=new android.app.ActivityManager.MemoryInfo(); getSystemService(android.app.ActivityManager.class).getMemoryInfo(info);
        long delta=MemoryUnits.bytes(info.availMem-ramBefore);
        String message="RAM change: "+(delta>=0?"+":"")+delta+" MB\nUsed: "+MemoryUnits.bytes(info.totalMem-info.availMem)+" / "+MemoryUnits.bytes(info.totalMem)+" MB";
        showMemoryFeedback(message,count);
    };
    private void showMemoryFeedback(String message,int count){
        lastMemoryMessage=message;
        android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();
        lastFeedbackDelivery="Toast requested; notification permission/channel blocked";
        android.app.NotificationManager manager=getSystemService(android.app.NotificationManager.class);
        boolean permission=Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
        android.app.NotificationChannel old=manager.getNotificationChannel("ram"),channel=manager.getNotificationChannel("ram_results");
        if(permission&&manager.areNotificationsEnabled()&&(old==null||old.getImportance()!=android.app.NotificationManager.IMPORTANCE_NONE)&&(channel==null||channel.getImportance()!=android.app.NotificationManager.IMPORTANCE_NONE)){
            android.app.NotificationChannel results=new android.app.NotificationChannel("ram_results","RAM result popups",android.app.NotificationManager.IMPORTANCE_HIGH); results.enableVibration(false); results.setSound(null,null); manager.createNotificationChannel(results);
            try { manager.notify(2,new android.app.Notification.Builder(this,"ram_results").setSmallIcon(R.drawable.ic_tasks).setContentTitle(count>0?count+" item(s) closed":"RAM feedback test").setContentText(message.replace('\n',' ')).setStyle(new android.app.Notification.BigTextStyle().bigText(message)).setTimeoutAfter(20000).setAutoCancel(true).build()); lastFeedbackDelivery="Toast and notification requested; banner visibility needs device check"; }
            catch(SecurityException revoked){ /* Permission can change while the result is pending; the toast still works. */ }
        }
    }
    /** Application-owned and coalesced; survives Activity finish/destroy without notification permission. */
    public void reportMemoryResult(int count,long before){
        if(count<=0) return;
        Runnable queue=()->{ if(pendingRamCount==0) ramBefore=before; pendingRamCount+=count; main.removeCallbacks(memoryReport); main.postDelayed(memoryReport,1200); };
        if(Looper.myLooper()==Looper.getMainLooper()) queue.run(); else main.post(queue);
    }
    /** Publish while the Activity is still foreground, then let the system retain it after finish. */
    public void flushMemoryFeedback(){ if(Looper.myLooper()!=Looper.getMainLooper()){ main.post(this::flushMemoryFeedback); return; } main.removeCallbacks(memoryReport); memoryReport.run(); }
    public void testMemoryFeedback(){ android.app.ActivityManager.MemoryInfo info=new android.app.ActivityManager.MemoryInfo(); getSystemService(android.app.ActivityManager.class).getMemoryInfo(info); showMemoryFeedback("RAM feedback test\nUsed: "+MemoryUnits.bytes(info.totalMem-info.availMem)+" / "+MemoryUnits.bytes(info.totalMem)+" MB",0); }
    protected ExecutorService memoryExecutor(){ return memoryWorker; }
    public void backendHealthy(){ recoveryAttempts=0; }
    public void request(String label,long timeout,Callable<JSONObject> operation,Consumer<JSONObject> complete){
        pendingRequests.incrementAndGet();
        BackendRequests.submit(main,worker,timeout,operation,result->{ pendingRequests.decrementAndGet(); complete.accept(result); },()->{ pendingRequests.decrementAndGet(); recoverBackend(label); complete.accept(BackendRequests.uncertain(label+" timed out; outcome may be unknown. Refresh after reconnect.")); });
    }
    public void requestMemory(String label,long timeout,Callable<JSONObject> operation,Consumer<JSONObject> complete){
        BackendRequests.submit(main,memoryExecutor(),timeout,operation,complete,()->complete.accept(BackendRequests.error(label+" timed out; task controls remain available")));
    }
    public void recoverBackend(String reason){
        boolean manual=reason.equals("Manual reconnect"); if(manual) recoveryAttempts=0;
        ExecutorService old=worker; worker=Executors.newSingleThreadExecutor(); old.shutdownNow();
        ServiceConnection previous=connection; connection=null; connectionGeneration++; backend=null; binding=false;
        if(previous!=null) worker.execute(()->{ try { Shizuku.unbindUserService(args,previous,true); } catch(Exception ignored){} });
        status=manual?"Reconnecting Shizuku…":reason+" timed out. Reconnecting without repeating the action."; notifyChanged();
        if(recoveryAttempts++<1) main.postDelayed(()->connect(false),500); else { status="Repeated timeout. Open Connect to retry manually."; notifyChanged(); }
    }
    void quickSwitchFromShortcut(ResultReceiver reply){
        if(reply==null) return;
        if(backend!=null){ quickSwitch(reply); return; }
        if(pendingQuickSwap!=null) return;
        pendingQuickSwap=reply;
        connect(false);
        main.postDelayed(()->{
            if(pendingQuickSwap!=reply) return;
            pendingQuickSwap=null;
            android.widget.Toast.makeText(this,"Connect TaskDeck to Shizuku first",android.widget.Toast.LENGTH_LONG).show();
        },5000);
    }

    private void quickSwitch(ResultReceiver reply){
        if(pendingRequests.get()>0){ android.widget.Toast.makeText(this,"Wait for the current action to finish",android.widget.Toast.LENGTH_SHORT).show(); return; }
        ITaskBackend service=backend;
        if(service==null){ android.widget.Toast.makeText(this,"Connect TaskDeck to Shizuku first",android.widget.Toast.LENGTH_LONG).show(); connect(false); return; }
        request("Quick Swap Apps",5000,()->new JSONObject(service.switchPreviousTask()),result->{
            if(result.has("error")){ android.widget.Toast.makeText(this,result.optString("error"),android.widget.Toast.LENGTH_LONG).show(); return; }
            if(result.optBoolean("home")){
                Bundle home=new Bundle();
                home.putString("package",result.optString("package"));
                reply.send(1,home);
            }
        });
    }
    public void verifyRestart(ITaskBackend service,JSONObject task,int[] previous,long before){
        requestMemory("Launcher verification",4000,()->new JSONObject(service.verifyLauncherRestart(task.optString("package"),previous)),result->{
            if(result.has("error")) result=BackendRequests.uncertain("Restart requested; verification unavailable: "+result.optString("error"));
            lastOperation=OperationResults.report(new JSONArray().put(OperationResults.item(task,"Restart launcher",result)));
            android.widget.Toast.makeText(this,lastOperation.optString("summary"),android.widget.Toast.LENGTH_LONG).show();
            if(result.optBoolean("verified",false)&&!result.has("error")){ reportMemoryResult(1,before); flushMemoryFeedback(); }
        });
    }
    private ServiceConnection connection;
    private ServiceConnection newConnection(int generation){ return new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name,IBinder binder) {
            main.post(()->{
                if(generation!=connectionGeneration) return; binding=false; pendingPermissionRequest=false;
                if(binder==null||!binder.isBinderAlive()){ disconnected("Task backend did not respond."); return; }
                backend=ITaskBackend.Stub.asInterface(binder); status="Connected. Reading tasks…"; notifyChanged();
                ResultReceiver reply=pendingQuickSwap;
                pendingQuickSwap=null;
                if(reply!=null) quickSwitch(reply);
            });
        }
        @Override public void onServiceDisconnected(ComponentName name) { main.post(()->{ if(generation==connectionGeneration) disconnected("Task backend disconnected. Reconnect to continue."); }); }
        @Override public void onBindingDied(ComponentName name) { main.post(()->{ if(generation==connectionGeneration) disconnected("Task backend stopped. Reconnect to continue."); }); }
    }; }
    private final Shizuku.OnBinderReceivedListener received=()->main.post(()->{
        status="Shizuku available. Connect to grant access.";
        connect(false);
    });
    private final Shizuku.OnBinderDeadListener dead=()->main.post(()->disconnected("Shizuku stopped. Start it again, then reconnect."));
    private final Shizuku.OnRequestPermissionResultListener permission=(code,result)->main.post(()->{
        if(result==PackageManager.PERMISSION_GRANTED){ binding=false; connect(false); } else disconnected("Shizuku access denied. Enable it in Shizuku to continue.");
    });
    @Override public void onCreate() {
        super.onCreate();
        if((getPackageName()+":hotkey").equals(Application.getProcessName())) return;
        android.content.SharedPreferences preferences=getSharedPreferences("settings",MODE_PRIVATE);
        if(!preferences.contains("shortcutChord")) preferences.edit().putBoolean("shortcutEnabled",false).apply();
        preferences.registerOnSharedPreferenceChangeListener(shortcutSettingsListener);
        if(preferences.contains("shortcutChord")||preferences.contains("quickSwitchChord")||preferences.contains(DisplayResolver.LAUNCH_SCREEN)) publishShortcutSettings(preferences);
        BroadcastReceiver hotkeyConnection=new BroadcastReceiver(){
            @Override public void onReceive(Context context,Intent intent){
                if(recordingShortcut) publishRecording();
            }
        };
        IntentFilter connected=new IntentFilter(HotkeyStateProvider.CONNECTED);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(hotkeyConnection,connected,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(hotkeyConnection,connected,getPackageName()+".HOTKEY_INTERNAL",null);
        Shizuku.addBinderReceivedListenerSticky(received); Shizuku.addBinderDeadListener(dead); Shizuku.addRequestPermissionResultListener(permission);
    }

    private void publishShortcutSettings(SharedPreferences prefs){
        Bundle values=new Bundle();
        values.putString(HotkeyStateProvider.DECK_CHORD,prefs.getString(HotkeyStateProvider.DECK_CHORD,""));
        values.putBoolean(HotkeyStateProvider.DECK_ENABLED,prefs.getBoolean(HotkeyStateProvider.DECK_ENABLED,false));
        values.putString(HotkeyStateProvider.SWAP_CHORD,prefs.getString(HotkeyStateProvider.SWAP_CHORD,""));
        values.putBoolean(HotkeyStateProvider.SWAP_ENABLED,prefs.getBoolean(HotkeyStateProvider.SWAP_ENABLED,false));
        values.putString(DisplayResolver.LAUNCH_SCREEN,prefs.getString(DisplayResolver.LAUNCH_SCREEN,DisplayResolver.BOTTOM));
        values.putString(DisplayResolver.TOP_DISPLAY,prefs.getString(DisplayResolver.TOP_DISPLAY,DisplayResolver.MAIN));
        values.putInt(DisplayResolver.LAST_DISPLAY,prefs.getInt(DisplayResolver.LAST_DISPLAY,DisplayResolver.NONE));
        values.putBoolean(DisplayResolver.EXTERNAL,prefs.getBoolean(DisplayResolver.EXTERNAL,false));
        publishHotkeyState("configuration",values);
    }

    void setShortcutRecording(boolean recording){
        if(recordingShortcut==recording) return;
        recordingShortcut=recording;
        publishRecording();
    }

    private void publishRecording(){
        Bundle values=new Bundle();
        values.putBinder("owner",recordingShortcut?recordingOwner:null);
        publishHotkeyState("recording",values);
    }

    private void publishHotkeyState(String method,Bundle values){
        try { HotkeyStateProvider.publish(this,method,values); }
        catch(RuntimeException error){ android.util.Log.w("TaskDeckHotkey","Could not sync "+method,error); }
    }
    private void disconnected(String message) { connectionGeneration++; backend=null; binding=false; pendingPermissionRequest=false; status=message; notifyChanged(); }
    public void notifyChanged() { main.post(()->{ if(changed!=null) changed.run(); }); }
    /** Recheck broker access off the UI thread after returning from Android/Shizuku settings. */
    public void verifyLiveAccess(){
        ITaskBackend service=backend; if(service==null) return;
        requestMemory("Access status",3000,()->new JSONObject().put("allowed",Shizuku.pingBinder()&&Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED&&service.asBinder().isBinderAlive()),result->{
            if(backend!=service||result.has("error")) return;
            if(!result.optBoolean("allowed")) disconnected("Shizuku access is no longer available. Start it and authorize TaskDeck again.");
        });
    }
    protected JSONObject beginUserServiceBinding(ServiceConnection target,boolean request) throws Exception {
        if(!Shizuku.pingBinder()) return BackendRequests.error("Shizuku is not running. Open Shizuku and start it first.");
        if(Shizuku.getVersion()<13) return BackendRequests.error("Shizuku 13 or newer is required.");
        if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){
            if(request) Shizuku.requestPermission(1);
            return new JSONObject().put("permissionRequired",true);
        }
        if(Thread.currentThread().isInterrupted()) throw new InterruptedException("Binding cancelled");
        Shizuku.bindUserService(args,target); return new JSONObject().put("binding",true);
    }
    public void connect(boolean request){
        if(request){ recoveryAttempts=0; if(binding){ pendingPermissionRequest=true; return; } }
        if(backend!=null){ notifyChanged(); return; } if(binding) return;
        binding=true; int generation=++connectionGeneration; status="Connecting to the task backend…"; notifyChanged();
        ServiceConnection target=newConnection(generation); connection=target;
        BackendRequests.submit(main,worker,12000,()->beginUserServiceBinding(target,request),result->{
            if(generation!=connectionGeneration) return;
            if(result.has("error")){ disconnected(result.optString("error")); return; }
            if(result.optBoolean("permissionRequired")){
                binding=false;
                if(pendingPermissionRequest&&!request){ pendingPermissionRequest=false; connect(true); return; }
                status="Approve TaskDeck in Shizuku, then connect."; notifyChanged();
            }
        },()->{ if(generation==connectionGeneration&&binding) recoverBackend("Connection"); });
        main.postDelayed(()->{ if(generation==connectionGeneration&&binding) recoverBackend("Connection"); },12000);
    }
}
