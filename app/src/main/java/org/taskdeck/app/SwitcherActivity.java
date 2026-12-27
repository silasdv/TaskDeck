package org.taskdeck.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

/** Explicit card selection never depends on ListView focus or Android's touch mode. */
public class SwitcherActivity extends Activity {
    enum Page { APPS, SETUP, CONNECT, CHORD, CONFIRM, SHORTCUTS, RESULTS, WINDOWS, SETTINGS, MEMORY, COMPLETE, MAPPING, BIND, DOCKSTYLE, DOCKLOOK, DOCKBEHAVIOR, PICKER, PAGING, ACCENT, BACKUP }
    private static final int DECK_GAP=8;
    private List<Integer> screenList=Collections.emptyList(),screenOrder=Collections.emptyList(); private Set<String> screenCurrent=Collections.emptySet(); private int mainDisplay; private ScreenSections sections; private LinearLayout[] splitRows;
    private TaskDeckApp app;
    private Page page;
    private DeckTheme theme;
    private LinearLayout root,cardRow,sidebar;
    private FrameLayout appContent;
    private ScrollView appScroll;
    private GridLayout appGrid;
    private TextView compactMemory;
    private QuickAccessDock dock; private Page pickerReturn=Page.SETTINGS; private boolean dockZone; private int dockIndex,pickerPage;
    private Button ramButton,pickerPrevious,pickerNext,pagePrevious,pageNext; private List<JSONObject> pickerApps;
    private List<String> previewApps; private int previewCount=-1,previewLeft=-1,previewRight=-1; private LinearLayout previewHost; private QuickAccessDock previewDock; private Button previewMinus,previewPlus,previewRightMinus,previewRightPlus;
    private String pickerQuery=""; private LinearLayout pickerRows; private EditText pickerSearch; private final List<Button> pickerOptions=new ArrayList<>();
    private Button setupPrevious,setupNext;
    private int gridColumns=1,renderWidth,renderHeight,iconAccent;
    private HorizontalScrollView rail;
    private TextView status,memory,recordLive,recordSaved,backgroundInfo;
    private LinearLayout formMain,formInfo,memoryBars,systemRamPanel,systemRamChart;
    private int settingsCategory,ramPage;
    private final List<Button> categories=new ArrayList<>(),colorDots=new ArrayList<>(),setupThemes=new ArrayList<>(),dockStyleChoices=new ArrayList<>(),dockSizeControls=new ArrayList<>();
    private int colorColumns=13;
    private final List<JSONObject> backgroundApps=new ArrayList<>();
    private Button saveChord;
    private PopupWindow protectionPopup;
    private ScrollView pageScroll;
    private boolean pendingRefresh,controllerMode=true,resetSelection=true,captureEntry=true;
    private boolean inlineCapture,inlineConfirm,setupProtection; private LinearLayout pickerRail;
    private TextView dockBehaviorTitle,dockBehaviorHelp;private String behaviorKey="always";private final Map<Button,String> behaviorKeys=new HashMap<>();private String settingsReturnLabel;private Button pickerSearchButton;private TextView protectionEdge;private boolean protectionDrag;private boolean refreshingTasks;private int pendingBulk;private float protectionTouchX,protectionTouchY; private int pickerAnimationSerial; private int setupAccentReturn=1; private int setupStep,controlIndex=-1,catalogGeneration,detailsPage;
    private boolean recordingQuickSwitch,readError,fitOverflow;
    private String memoryStatus="Not sampled";
    private JSONObject windowGroup;
    private String bindingAction="open";
    private TextView operationInfo;
    private final List<JSONObject> rawTasks=new ArrayList<>();
    private JSONObject entryTask; private boolean tasksFresh;
    private final List<JSONObject> tasks=new ArrayList<>();
    private final List<View> cards=new ArrayList<>();
    private final android.util.LruCache<String,Drawable.ConstantState> iconCache=new android.util.LruCache<>(64);
    private final List<Button> controls=new ArrayList<>(),tools=new ArrayList<>();
    private final DeckSelection selection=new DeckSelection();
    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean busy,toolZone;
    private int toolIndex,stickDirection;
    private final Set<String> heldKeys=new LinkedHashSet<>(),capturedKeys=new LinkedHashSet<>();
    private Integer captureDevice;
    private String feedback="";
    private Button pickerClearQuery,pickerClearDock;private TextView pickerCount,ramAgeLabel;private ScrollView pickerRailScroll;
    private List<String> undoDock;private String undoStyle;private boolean undoSwap;private long undoUntil;private Button undoButton;
    private JSONObject pendingImport;private int importPage,backupGeneration;private String backupMessage="";private boolean backupBusy;
    private long memorySampleAt=-1;private boolean samplingMemory;private String memorySampleError="";private int memoryRequestSerial;
    private final Runnable undoExpiry=()->{undoDock=null;if(undoButton!=null){int removed=controls.indexOf(undoButton);boolean focused=undoButton.hasFocus();controls.remove(undoButton);tools.remove(undoButton);if(controlIndex>removed)controlIndex--;ViewGroup parent=(ViewGroup)undoButton.getParent();if(parent!=null)parent.removeView(undoButton);undoButton=null;if(controllerMode&&focused){if(page==Page.APPS){toolIndex=Math.min(toolIndex,Math.max(0,tools.size()-1));markSelection();}else if(!controls.isEmpty()){int chosen=-1,distance=Integer.MAX_VALUE;for(int i=0;i<controls.size();i++)if(controls.get(i).isEnabled()&&controls.get(i).isShown()&&Math.abs(i-removed)<distance){chosen=i;distance=Math.abs(i-removed);}if(chosen>=0)focusControl(chosen);}}}};
    private final Runnable ramTick=new Runnable(){public void run(){if(ramAgeLabel!=null)ramAgeLabel.setText(sampleAge());main.postDelayed(this,5000);}};

    private final Runnable repeat=new Runnable(){ public void run(){ if(stickDirection!=0){ navigate(stickDirection); main.postDelayed(this,140); } } };
    private android.content.SharedPreferences prefs(){ return getSharedPreferences("settings",MODE_PRIVATE); }
    private int dp(int n){ return Math.round(n*getResources().getDisplayMetrics().density); }
    private GradientDrawable rounded(int color){ GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(18)); return d; }
    private TextView text(LinearLayout parent,String value,int size,boolean muted){
        TextView view=new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(muted?theme.muted:theme.text); view.setPadding(0,dp(5),0,dp(5)); parent.addView(view); return view;
    }
    private Button button(LinearLayout parent,String value,Runnable action){
        Button b=new Button(this); b.setText(value); b.setAllCaps(false); b.setTextSize(13); b.setTextColor(theme.text); b.setFocusableInTouchMode(controllerMode); b.setDefaultFocusHighlightEnabled(false);
        String kind=ActionGlyph.kind(value); int tint=ActionGlyph.color(kind,theme); b.setTextColor(tint);
        Drawable glyph=kind.equals("none")?null:kind.equals("kofi")?getDrawable(R.drawable.ic_kofi).mutate():kind.equals("github")?getDrawable(R.drawable.ic_github).mutate():kind.equals("shizuku")?getDrawable(R.drawable.ic_shizuku).mutate():kind.equals("playstation")?getDrawable(R.drawable.ic_playstation).mutate():kind.equals("googleplay")?getDrawable(R.drawable.ic_googleplay).mutate():new ActionGlyph(kind,tint);if(glyph!=null){if(kind.equals("github")||kind.equals("playstation")||kind.equals("googleplay"))glyph.setTint(theme.background==DeckTheme.named("light").background?Color.BLACK:Color.WHITE);glyph.setBounds(0,0,dp(18),dp(18));} b.setCompoundDrawables(glyph,null,null,null); b.setCompoundDrawablePadding(dp(7)); b.setMinWidth(0); b.setMinimumWidth(0);
        StateListDrawable bg=new StateListDrawable(); GradientDrawable focused=rounded(theme.selected); focused.setStroke(dp(3),theme.accent);
        GradientDrawable selected=rounded(theme.selected); selected.setStroke(dp(1),theme.accent);
        bg.addState(new int[]{android.R.attr.state_activated},focused); bg.addState(new int[]{android.R.attr.state_focused},focused); bg.addState(new int[]{android.R.attr.state_pressed},rounded(theme.selected)); bg.addState(new int[]{android.R.attr.state_selected},selected); bg.addState(new int[]{},rounded(theme.raised));
        boolean compact=getResources().getConfiguration().screenHeightDp<440;
        b.setBackground(new InsetDrawable(bg,0,dp(6),0,dp(6))); b.setBackgroundTintList(null); b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48)); b.setPadding(dp(10),dp(2),dp(10),dp(2)); b.setOnClickListener(v->{if(page==Page.SETTINGS&&formInfo!=null&&inside(b,formInfo))settingsReturnLabel=b.getText().toString();action.run();});
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2); params.setMargins(0,dp(2),dp(6),dp(2)); parent.addView(b,params); controls.add(b);
        if(value.equals("Back")){String label=ControllerBindings.badge(prefs(),"exit");Drawable badge=new ControllerBadge(label,theme.text);badge.setBounds(0,0,dp(ControllerBadge.symbol(label)||label.length()==1?20:28),dp(20));b.setCompoundDrawables(badge,null,null,null);b.setContentDescription("Back: "+label);compactButton(b);b.setStateListAnimator(null);b.setElevation(0);b.setTranslationZ(0);}
        return b;
    }
    private LinearLayout row(LinearLayout parent){ LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); parent.addView(row); return row; }
    private LinearLayout section(LinearLayout parent,String title,String description){
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(18),dp(12),dp(18),dp(12)); panel.setBackground(rounded(theme.surface));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=dp(12); parent.addView(panel,p);
        text(panel,title,20,false).setTypeface(null,Typeface.BOLD); if(!description.isEmpty()) text(panel,description,14,true); return panel;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state); app=(TaskDeckApp)getApplication();if("compact".equals(prefs().getString("dockStyle","thumb")))prefs().edit().putString("dockStyle","floating").apply(); if(prefs().contains("dockIconAccent")){if(prefs().getBoolean("dockIconAccent",false)&&prefs().getString("dockIconLook","original").equals("original"))prefs().edit().putString("dockIconLook","accent").apply();prefs().edit().remove("dockIconAccent").apply();}ControllerBindings.reserveStart(prefs()); if(!prefs().contains("dockIconSize"))prefs().edit().putInt("dockIconSize",QuickAccess.size(prefs())).apply(); setupStep=state==null?0:state.getInt("setupStep",0); settingsCategory=state==null?0:state.getInt("settingsCategory",0); ramPage=state==null?0:state.getInt("ramPage",0);
        if(Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if(state!=null&&"APPS".equals(state.getString("pickerReturn"))) pickerReturn=Page.APPS;
        Page initial=prefs().getBoolean("setupComplete",false)?Page.APPS:Page.SETUP;
        if(state!=null) try { initial=Page.valueOf(state.getString("page",initial.name())); } catch(IllegalArgumentException ignored){}
        if(initial==Page.CHORD || initial==Page.CONFIRM || initial==Page.WINDOWS || initial==Page.COMPLETE) initial=prefs().getBoolean("setupComplete",false)?Page.APPS:Page.SETUP;
        if(initial==Page.BIND) initial=Page.MAPPING; if(initial==Page.ACCENT){ initial=Page.SETTINGS; settingsCategory=2; }
        if(initial==Page.SETUP&&prefs().getBoolean("setupComplete",false)) initial=Page.SETTINGS;
        if(getLastNonConfigurationInstance() instanceof JSONObject){ entryTask=(JSONObject)getLastNonConfigurationInstance(); captureEntry=false; }
        if(state!=null){recordingQuickSwitch=state.getBoolean("recordingQuickSwap");inlineCapture=state.getBoolean("inlineCapture");inlineConfirm=state.getBoolean("inlineConfirm");}
        if(state!=null){memorySampleAt=state.getLong("memorySampleAt",-1);importPage=state.getInt("importPage",0);try{if(state.containsKey("pendingImport"))pendingImport=new JSONObject(state.getString("pendingImport"));}catch(JSONException ignored){}}
        if(state!=null&&state.getLong("undoUntil",0)>SystemClock.elapsedRealtime()){undoDock=state.getStringArrayList("undoDock");undoStyle=state.getString("undoStyle","thumb");undoSwap=state.getBoolean("undoSwap");undoUntil=state.getLong("undoUntil");main.postDelayed(undoExpiry,undoUntil-SystemClock.elapsedRealtime());}
        IntentFilter packages=new IntentFilter();packages.addDataScheme("package");
        for(String action:new String[]{Intent.ACTION_PACKAGE_ADDED,Intent.ACTION_PACKAGE_REMOVED,Intent.ACTION_PACKAGE_REPLACED,Intent.ACTION_PACKAGE_CHANGED})packages.addAction(action);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(packageUpdates,packages,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(packageUpdates,packages);
        show(initial); if(initial==Page.PICKER) showPicker();
        screenCheckPending=state==null||state.getBoolean("screenCheckPending");
    }
    @Override public Object onRetainNonConfigurationInstance(){ return entryTask; }
    @Override public void onSaveInstanceState(Bundle out){ out.putString("page",page.name()); out.putInt("setupStep",setupStep); out.putInt("settingsCategory",settingsCategory); out.putInt("ramPage",ramPage); out.putString("pickerReturn",pickerReturn.name()); out.putBoolean("recordingQuickSwap",recordingQuickSwitch);out.putBoolean("inlineCapture",inlineCapture);out.putBoolean("inlineConfirm",inlineConfirm);if(undoDock!=null){out.putStringArrayList("undoDock",new ArrayList<>(undoDock));out.putString("undoStyle",undoStyle);out.putBoolean("undoSwap",undoSwap);out.putLong("undoUntil",undoUntil);}if(pendingImport!=null)out.putString("pendingImport",pendingImport.toString());out.putInt("importPage",importPage);out.putLong("memorySampleAt",memorySampleAt);out.putBoolean("screenCheckPending",screenCheckPending);super.onSaveInstanceState(out); }
    @Override protected void onResume(){
        super.onResume();resumed=true;if(screenCheckPending){screenCheckPending=false;if(!moveToPreferredScreen(getIntent()))afterOpen(getIntent());}int shownOn=DisplayResolver.current(this);if(shownOn!=DisplayResolver.NONE)prefs().edit().putInt(DisplayResolver.LAST_DISPLAY,shownOn).apply();if(packageUiDirty){renderDock();packageUiDirty=false;} app.setShortcutRecording(inlineCapture||inlineConfirm||page==Page.CHORD || page==Page.CONFIRM || page==Page.BIND);
        app.changed=this::connectionChanged; app.verifyLiveAccess(); if(page==Page.SETUP || page==Page.SETTINGS || page==Page.SHORTCUTS) show(page);main.removeCallbacks(ramTick);main.post(ramTick); updateStatus();
        if(app.backend!=null) refresh(); else app.connect(false);
    }
    @Override protected void onPause(){resumed=false;main.removeCallbacks(ramTick);main.removeCallbacks(coverCheck); app.changed=null; app.setShortcutRecording(false); stopStick(); super.onPause(); }
    @Override protected void onNewIntent(Intent intent){ super.onNewIntent(intent); if(intent.getBooleanExtra("refocus",false)) return; setIntent(intent); if(intent.getBooleanExtra("controllerEntry",false)) controllerMode=true; resetSelection=true; captureEntry=true; entryTask=null; tasksFresh=false; show(prefs().getBoolean("setupComplete",false)?Page.APPS:Page.SETUP); if(app.backend!=null) refresh(); screenCheckPending=true; }
    private boolean screenCheckPending;
    /** Launcher and notification entry points cannot pick a screen, so move to the preferred one once per launch. Checked on resume and kept across the recreation a display move causes, because onNewIntent still reports the old display. */
    private boolean moveToPreferredScreen(Intent intent){
        if(intent==null||intent.getBooleanExtra("screenRedirect",false)||DisplayResolver.LAST.equals(prefs().getString(DisplayResolver.LAUNCH_SCREEN,DisplayResolver.BOTTOM))) return false;
        int target=DisplayResolver.target(this,prefs()),current=DisplayResolver.current(this);
        if(target==DisplayResolver.NONE||current==DisplayResolver.NONE||target==current) return false;
        return relaunchOn(intent,target,null);
    }
    private boolean relaunchOn(Intent intent,int display,String step){
        Intent again=new Intent(intent).setClass(this,SwitcherActivity.class).putExtra("screenRedirect",true).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);if(step!=null)again.putExtra(step,true);
        try { startActivity(again,DisplayResolver.on(display)); return true; }
        catch(RuntimeException failure){ android.util.Log.w("TaskDeckDisplay","Could not move TaskDeck to display "+display,failure); return false; }
    }
    /** Once a launch has settled on its screen, make sure no other app's window hides TaskDeck. */
    private void afterOpen(Intent intent){
        main.removeCallbacks(coverCheck);coverTries=0;openedAt=SystemClock.uptimeMillis();
        if(intent==null||!DisplayResolver.dualScreen(this)) return;
        if(Build.VERSION.SDK_INT>=35&&!intent.getBooleanExtra("covered",false)) main.postDelayed(coverCheck,100);
    }
    private final Runnable coverCheck=this::checkCovered;
    private int coverTries; private long focusedAt,openedAt; private boolean presented; private java.util.function.Consumer<Boolean> presentation;
    /** A Presentation window (dual-screen emulators draw their second screen this way) sits above apps and keeps TaskDeck's focus while hiding it. Android 15+ reports whether TaskDeck is actually on screen; visible windows report within ~10 ms of focus, so 150 ms without a report means covered. */
    private void checkCovered(){
        if(!resumed||presented) return;
        Intent intent=getIntent();
        // A suspended app needs about a second to pause and remove its window.
        if(!hasWindowFocus()||SystemClock.uptimeMillis()-Math.max(focusedAt,openedAt)<(intent.getBooleanExtra("suspended",false)?2500:150)){ if(++coverTries<40) main.postDelayed(coverCheck,100); return; }
        // Suspending remembers the covering app, so wait briefly for this launch's task list.
        if(!tasksFresh&&app.backend!=null&&++coverTries<40){ main.postDelayed(coverCheck,100); return; }
        // A chosen screen (top/bottom) is kept by suspending the covering app; Last used has no fixed screen, so it moves instead.
        if(!DisplayResolver.LAST.equals(prefs().getString(DisplayResolver.LAUNCH_SCREEN,DisplayResolver.BOTTOM))&&!intent.getBooleanExtra("suspended",false)&&suspendOtherScreen(intent)) return;
        int other=DisplayResolver.other(DisplayResolver.screens(this),DisplayResolver.current(this),prefs().getString(DisplayResolver.TOP_DISPLAY,DisplayResolver.MAIN));
        if(other!=DisplayResolver.NONE) relaunchOn(intent,other,"covered");
    }
    /** Goes Home on the other screen (most games pause), then brings TaskDeck back so the controller stays with it. */
    private boolean suspendOtherScreen(Intent intent){
        int current=DisplayResolver.current(this),other=DisplayResolver.other(DisplayResolver.screens(this),current,prefs().getString(DisplayResolver.TOP_DISPLAY,DisplayResolver.MAIN));
        if(other==DisplayResolver.NONE) return false;
        Intent home=new Intent(Intent.ACTION_MAIN).addCategory(other==Display.DEFAULT_DISPLAY?Intent.CATEGORY_HOME:Intent.CATEGORY_SECONDARY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        android.content.pm.ResolveInfo resolved=getPackageManager().resolveActivity(home,PackageManager.MATCH_DEFAULT_ONLY);
        if(resolved!=null&&resolved.activityInfo!=null&&!"android".equals(resolved.activityInfo.packageName)) home.setPackage(resolved.activityInfo.packageName);
        JSONObject covering=tasksFresh?ScreenSections.current(rawTasks,other):null;
        try { startActivity(home,DisplayResolver.on(other)); }
        catch(RuntimeException failure){ android.util.Log.w("TaskDeckDisplay","Could not go Home on display "+other,failure); return false; }
        return relaunchOn(covering==null||covering.optBoolean("home")?intent:new Intent(intent).putExtra("suspendedTask",covering.toString()),current,"suspended");
    }
    /** The app suspended for this launch, while it should still feel current (ScreenSections.resumable). */
    private JSONObject resumable(){ return screenOrder.size()<2?null:ScreenSections.resumable(rawTasks,suspendedTask()); }
    private JSONObject suspendedTask(){
        String saved=getIntent()==null?null:getIntent().getStringExtra("suspendedTask"); if(saved==null) return null;
        try { return new JSONObject(saved); } catch(JSONException broken){ return null; }
    }
    /** Back/Exit: like upstream it just closes TaskDeck, unless an app was suspended only to show TaskDeck; that app comes back. */
    private void exitSwitcher(){
        JSONObject suspended=resumable(); ITaskBackend backend=app.backend;
        if(suspended!=null&&backend!=null&&!busy) returnToPrevious(backend,suspended); else finish();
    }
    @Override public void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(Build.VERSION.SDK_INT<35||presentation!=null) return;
        presentation=shown->{presented=shown; if(shown) main.removeCallbacks(coverCheck);};
        try { getWindowManager().registerTrustedPresentationListener(getWindow().getDecorView().getWindowToken(),new android.window.TrustedPresentationThresholds(0.5f,0.25f,20),getMainExecutor(),presentation); }
        catch(RuntimeException unsupported){ presentation=null; presented=true; }
    }
    @Override public void onDetachedFromWindow(){
        if(Build.VERSION.SDK_INT>=35&&presentation!=null) try { getWindowManager().unregisterTrustedPresentationListener(presentation); } catch(RuntimeException ignored){}
        presentation=null; super.onDetachedFromWindow();
    }
    private void connectionChanged(){
        if(isFinishing() || isDestroyed()) return;
        if(page==Page.SETUP){ show(Page.SETUP); }
        if(app.backend==null){memoryRequestSerial++;samplingMemory=false;memorySampleError="Shizuku disconnected";feedback="Shizuku disconnected · Refresh to reconnect"; busy=false;refreshingTasks=false;pendingBulk=0; catalogGeneration++; rawTasks.clear(); backgroundApps.clear(); tasks.clear(); selection.update(Collections.emptyList()); if(page==Page.APPS){ renderCards(); updateMemory(); } updateStatus(); }
        else { updateStatus(); refresh(); }
        if(page==Page.SETTINGS && settingsCategory==0) show(Page.SETTINGS);
    }
    private void show(Page next){
        String settingsFocus=next==Page.SETTINGS&&page!=Page.SETTINGS&&page!=Page.APPS?settingsReturnLabel:null;
        if(next!=Page.APPS)pendingBulk=0;
        if(dockConfig(next)&&!dockConfig(page)){previewApps=null;previewCount=-1;previewLeft=-1;previewRight=-1;}
        if(next==Page.ACCENT){ next=Page.SETTINGS; settingsCategory=2; }
        // A toggle redraws Settings; keep the detail pane (landscape) or page (portrait) where it was, in the same category only.
        boolean sameSettings=page==Page.SETTINGS&&next==Page.SETTINGS&&settingsCategory==renderedCategory; int restoreInfoY=sameSettings&&infoScroll!=null?infoScroll.getScrollY():0;
        int restoreY=(page==Page.SETUP && next==Page.SETUP || sameSettings && infoScroll==null) && pageScroll!=null?pageScroll.getScrollY():0;
        int restoreFocus=page==next&&next!=Page.APPS&&next!=Page.PICKER?controlIndex:-1;
        if(next==Page.APPS){ resetSelection=true; selection.first(); }
        if(protectionPopup!=null) protectionPopup.dismiss(); pageScroll=null; infoScroll=null;
        stopStick(); feedback=""; app.setShortcutRecording(next==Page.CHORD || next==Page.CONFIRM || next==Page.BIND); page=next; toolZone=false; dockZone=false; dock=null; ramButton=null; pagePrevious=null; pageNext=null;
        controls.clear(); controlIndex=-1; tools.clear(); cards.clear(); cardRow=null; rail=null; appScroll=null; appGrid=null; appContent=null; compactMemory=null; operationInfo=null; memoryBars=null; systemRamPanel=null; systemRamChart=null; categories.clear(); colorDots.clear(); setupThemes.clear();behaviorKeys.clear();dockBehaviorTitle=null;dockBehaviorHelp=null; dockStyleChoices.clear(); dockSizeControls.clear(); setupPrevious=null; setupNext=null; renderWidth=0; renderHeight=0; status=null; memory=null;ramAgeLabel=null;undoButton=null;
        theme=DeckTheme.resolve(prefs().getString("theme","dark"),getResources().getConfiguration().uiMode).withAccent(prefs().getString("accentColor","theme"));if(page==Page.APPS)theme=theme.mainScreen();
        if(iconAccent!=theme.accent){ iconCache.evictAll(); iconAccent=theme.accent; }
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(theme.background); root.setPadding(dp(12),dp(6),dp(12),dp(6));
        root.setOnApplyWindowInsetsListener((view,insets)->{
            if(Build.VERSION.SDK_INT>=30){ android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()); view.setPadding(dp(12)+bars.left,dp(6)+bars.top,dp(12)+bars.right,dp(6)+bars.bottom); }
            else view.setPadding(dp(12)+insets.getSystemWindowInsetLeft(),dp(6)+insets.getSystemWindowInsetTop(),dp(12)+insets.getSystemWindowInsetRight(),dp(6)+insets.getSystemWindowInsetBottom());
            return insets;
        }); root.setFocusableInTouchMode(true); setContentView(root); if(!controllerMode) root.requestFocus();
        if(page==Page.APPS) appsPage(); else if(page==Page.SETUP) setupPage(); else if(page==Page.CONNECT) connectPage(); else if(page==Page.SHORTCUTS) shortcutsPage(); else if(page==Page.RESULTS) resultsPage(); else if(page==Page.WINDOWS) windowsPage(); else if(page==Page.SETTINGS) settingsPage(); else if(page==Page.MEMORY) memoryPage(); else if(page==Page.COMPLETE) completionPage(); else if(page==Page.MAPPING) mappingPage(); else if(page==Page.BIND) bindPage(); else if(dockConfig(page)) dockStylePage();  else if(page==Page.DOCKBEHAVIOR) dockBehaviorPage(); else if(page==Page.PICKER) pickerPage(); else if(page==Page.PAGING) pagingMappingPage(); else if(page==Page.BACKUP) backupPage();  else recordPage();
        accessibleForms();addUndoBar();updateActionAvailability();
        if(restoreY>0 && pageScroll!=null){ ScrollView scroll=pageScroll; main.post(()->scroll.scrollTo(0,restoreY)); }
        if(restoreInfoY>0 && infoScroll!=null){ ScrollView scroll=infoScroll; main.post(()->scroll.scrollTo(0,restoreInfoY)); }
        renderedCategory=page==Page.SETTINGS?settingsCategory:-1;
        if(controllerMode && restoreFocus>=0 && restoreFocus<controls.size()){ int index=restoreFocus;focusControl(index); LinearLayout renderedRoot=root; main.post(()->{ if(root==renderedRoot) focusControl(index); }); }
        if(controllerMode&&restoreFocus<0&&next!=Page.APPS&&next!=Page.COMPLETE&&controls.size()>1) focusControl(next==Page.ACCENT?Math.max(0,Arrays.asList(DeckTheme.ACCENT_KEYS).indexOf(prefs().getString("accentColor","theme")))+1:next==Page.RESULTS?0:next==Page.SETTINGS?1+settingsCategory:next==Page.PICKER&&!pickerOptions.isEmpty()?controls.indexOf(pickerOptions.get(0)):1);
        if(settingsFocus!=null){for(int i=0;i<controls.size();i++)if(controls.get(i) instanceof Button&&settingsFocus.contentEquals(((Button)controls.get(i)).getText())){focusControl(i);break;}}
        boundMenuButtons(formMain); boundMenuButtons(formInfo); applySystemBars(); root.requestApplyInsets();
    }
    private boolean landscape(){ return getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE; }
    /** The scrolling settings detail pane in landscape, and the category it showed, so a redraw keeps its position. */
    private ScrollView infoScroll; private int renderedCategory=-1;
    private void formPage(String title){
        LinearLayout heading=row(root); TextView label=text(heading,title,23,false); label.setTypeface(null,Typeface.BOLD); label.setMaxLines(1); label.setEllipsize(android.text.TextUtils.TruncateAt.END); label.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button back=button(heading,"Back",this::back); ((LinearLayout.LayoutParams)back.getLayoutParams()).leftMargin=dp(24);
        LinearLayout content=new LinearLayout(this); content.setOrientation(landscape()?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(landscape()) root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        else { pageScroll=new ScrollView(this); root.addView(pageScroll,new LinearLayout.LayoutParams(-1,0,1)); pageScroll.addView(content); }
        formMain=new LinearLayout(this); formInfo=new LinearLayout(this);
        for(LinearLayout pane:new LinearLayout[]{formMain,formInfo}){ pane.setOrientation(LinearLayout.VERTICAL); pane.setPadding(dp(12),dp(7),dp(12),dp(7)); pane.setBackground(rounded(theme.surface)); }
        if(landscape()){
            LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-1,1.15f); left.rightMargin=dp(12); content.addView(formMain,left);
            // Long categories (Behavior on dual-screen devices) outgrow short landscape screens; controller focus scrolls via requestRectangleOnScreen.
            infoScroll=new ScrollView(this); infoScroll.setFillViewport(true); infoScroll.setBackground(formInfo.getBackground()); infoScroll.setClipToOutline(true); formInfo.setBackground(null);
            content.addView(infoScroll,new LinearLayout.LayoutParams(0,-1,1)); infoScroll.addView(formInfo,new ScrollView.LayoutParams(-1,-1));
        } else { content.addView(formMain,new LinearLayout.LayoutParams(-1,-2)); LinearLayout.LayoutParams info=new LinearLayout.LayoutParams(-1,-2); info.topMargin=dp(10); content.addView(formInfo,info); }
        status=smallNote(formInfo,""); status.setVisibility(View.GONE);
    }
    private TextView note(LinearLayout parent,String value){ TextView v=text(parent,value,13,true); v.setPadding(0,dp(2),0,dp(2)); return v; }
    private String actionFor(String key){ switch(key){ case "A":return "open"; case "B":return "exit"; case "X":return "close"; case "Y":return "clear"; case "Select":return "options"; case "L1":return "move"; case "L2":return "swap"; default:return "others"; } }
    private Button controllerButton(LinearLayout parent,String key,String label,String icon,Runnable action){
        String printed=ControllerBindings.badge(prefs(),actionFor(key)); Button b=compactButton(button(parent,label,action));
        Drawable badge=new ControllerBadge(printed,theme.text); boolean shoulder=printed.length()>1&&!ControllerBadge.symbol(printed); badge.setBounds(0,0,dp(shoulder?25:22),dp(shoulder?18:22));
        b.setCompoundDrawables(badge,null,null,null); b.setCompoundDrawablePadding(dp(8)); StateListDrawable legend=new StateListDrawable();GradientDrawable focus=rounded(theme.selected);focus.setStroke(dp(2),theme.accent);legend.addState(new int[]{android.R.attr.state_activated},focus);legend.addState(new int[]{android.R.attr.state_focused},focus);legend.addState(new int[]{android.R.attr.state_pressed},focus);legend.addState(new int[]{},new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));b.setBackground(legend);b.setStateListAnimator(null);b.setElevation(0); String full=ControllerBindings.NAMES[Arrays.asList(ControllerBindings.ACTIONS).indexOf(actionFor(key))]; b.setTag("action:"+actionFor(key));b.setContentDescription(printed+": "+full); b.setTooltipText(full); b.setTextSize(key.equals("R1")?10:11); b.setPadding(dp(shoulder?9:7),dp(4),dp(shoulder?9:7),dp(4)); b.setSingleLine(true);
        int labelWidth = (int) Math.ceil(b.getPaint().measureText(label));
        b.setMinWidth(labelWidth + b.getCompoundPaddingLeft() + b.getCompoundPaddingRight());
        ((LinearLayout.LayoutParams)b.getLayoutParams()).rightMargin=dp(compactToolbar()?4:DECK_GAP); return b;
    }

    private void applySystemBars(){
        boolean light=theme.background==DeckTheme.named("light").background; getWindow().setStatusBarColor(theme.background); getWindow().setNavigationBarColor(theme.background);
        if(Build.VERSION.SDK_INT>=30&&getWindow().getInsetsController()!=null){ int flags=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; getWindow().getInsetsController().setSystemBarsAppearance(light?flags:0,flags); } else if(Build.VERSION.SDK_INT<30){ int mask=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR,flags=getWindow().getDecorView().getSystemUiVisibility(); getWindow().getDecorView().setSystemUiVisibility((flags&~mask)|(light?mask:0)); }
    }
    private void roundSettings(Button button){
        StateListDrawable states=new StateListDrawable(); for(int state:new int[]{android.R.attr.state_activated,android.R.attr.state_focused,android.R.attr.state_pressed,0}){ GradientDrawable shape=new GradientDrawable(); shape.setShape(GradientDrawable.OVAL); shape.setColor(state==0?theme.raised:theme.selected); if(state!=0) shape.setStroke(dp(2),theme.accent); states.addState(state==0?new int[]{}:new int[]{state},shape); } button.setBackground(states); button.setPadding(dp(9),0,dp(9),0);
    }
    /** With two screens, the current app is the front app on each screen, kept up to date as apps move; otherwise the app TaskDeck was opened from. */
    private boolean isCurrent(String pkg){ if(screenOrder.size()>1) return screenCurrent.contains(pkg); return entryTask!=null&&pkg.equals(entryTask.optString("package"))&&rawTasks.stream().anyMatch(t->pkg.equals(t.optString("package"))); }
    private String launchLabel(String pkg){ try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString(); } catch(Exception unavailable){ return pkg; } }
    private boolean processReported(String pkg){ for(List<JSONObject> rows:Arrays.asList(rawTasks,backgroundApps)) for(JSONObject task:rows) if(pkg.equals(task.optString("package"))&&Set.of("sampled","shared","partial").contains(task.optString("memoryState"))) return true; return false; }
    private void createDock(){
        dock=new QuickAccessDock(this,prefs(),new QuickAccessDock.Host(){
            public Drawable icon(String pkg){ return appIcon(pkg); } public String label(String pkg){ return launchLabel(pkg); } public boolean running(String pkg){ return processReported(pkg); } public boolean current(String pkg){ return isCurrent(pkg); }
            public void launch(String pkg){ dockZone=true; toolZone=false; dockIndex=Math.max(0,QuickAccess.displayOrder(prefs(),QuickAccess.read(prefs())).indexOf(pkg)); launchFavorite(pkg); }
            public void options(String pkg){ dockOptions(pkg); } public void add(){ showPicker(); } public void changed(){ renderDock(); }
            public boolean controller(){ return controllerMode; }
            public void touch(){ setInputMode(false); dockZone=false; if(dock!=null) dock.blur(); }
            public boolean screenSwipe(){ return screenOrder.size()>1&&prefs().getBoolean("dockSwipe",true); }
            public void launchOn(String pkg,boolean top){ dockZone=true; toolZone=false; dockIndex=Math.max(0,QuickAccess.displayOrder(prefs(),QuickAccess.read(prefs())).indexOf(pkg)); launchFavoriteOn(pkg,screenOrder.get(top?0:1)); }
        }); root.addView(dock,new LinearLayout.LayoutParams(-1,-2)); renderDock();
    }
    private void renderDock(){ if(dock==null||page!=Page.APPS) return; ((LinearLayout.LayoutParams)dock.getLayoutParams()).topMargin=dp(QuickAccess.read(prefs()).isEmpty()?DECK_GAP:DECK_GAP-4); dock.update(theme); if(dockZone&&controllerMode){ dockIndex=Math.max(0,Math.min(dock.items.size()-1,dockIndex)); dock.focusItem(dockIndex); } }
    private final Set<String> changedDockPackages=new HashSet<>();
    private boolean packageUiDirty,resumed;
    private final BroadcastReceiver packageUpdates=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent event){
            if(event.getData()==null || Intent.ACTION_PACKAGE_REMOVED.equals(event.getAction())&&event.getBooleanExtra(Intent.EXTRA_REPLACING,false))return;
            String pkg=event.getData().getSchemeSpecificPart();if(pkg==null)return;
            changedDockPackages.add(pkg);iconCache.remove(pkg);previewApps=null;packageUiDirty=true;
            if(resumed&&!isDestroyed()&&!isFinishing()){
                renderDock();packageUiDirty=false;
                if(page==Page.APPS&&!busy)refresh();
            }
        }
    };
    @Override protected void onDestroy(){unregisterReceiver(packageUpdates);super.onDestroy();}
    private void launchFavorite(String pkg){
        if(busy) return;
        if(changedDockPackages.contains(pkg)){launchFavoriteFresh(pkg);return;}
        ITaskBackend backend=app.backend;
        if(backend!=null) for(JSONObject task:rawTasks) if(pkg.equals(task.optString("package"))){
            busy=true;
            int screen=reopenScreen(task);
            app.request("Open dock app",5000,()->new JSONObject(openRecent(backend,task,screen)),result->{
                busy=false;
                if(isDestroyed()||isFinishing()) return;
                if(!result.has("error")) opened(screen!=DisplayResolver.NONE?screen:task.optInt("displayId",DisplayResolver.NONE)); else launchFavoriteFresh(pkg);
            });
            return;
        }
        launchFavoriteFresh(pkg);
    }
    /** Dock swipe: opens a Dock app on the chosen screen. Its running windows on the other screen move there (like Move); a stopped app restarts there. */
    private void launchFavoriteOn(String pkg,int screen){
        ITaskBackend backend=app.backend; if(busy) return;
        List<JSONObject> windows=new ArrayList<>(); for(JSONObject task:rawTasks) if(pkg.equals(task.optString("package"))) windows.add(task);
        if(backend==null||windows.isEmpty()||changedDockPackages.contains(pkg)){ launchFresh(pkg,screen); return; }
        List<JSONObject> away=new ArrayList<>(); JSONObject here=null;
        for(JSONObject window:windows) if(window.optBoolean("running")&&!window.optBoolean("launcher")&&!window.optBoolean("home")){
            int display=window.optInt("displayId",-1); if(display==screen){ if(here==null) here=window; } else if(screenOrder.contains(display)) away.add(window);
        }
        if(!away.isEmpty()){ confirmMove(()->moveWindows(away,Collections.nCopies(away.size(),screen),()->opened(screen))); return; }
        JSONObject task=here!=null?here:windows.get(0); busy=true;
        app.request("Open dock app",5000,()->new JSONObject(backend.openTaskOn(task.optInt("id"),task.optString("package"),screen)),result->{
            busy=false; if(isDestroyed()||isFinishing()) return;
            if(!result.has("error")) opened(screen); else launchFresh(pkg,screen);
        });
    }
    private void launchFavoriteFresh(String pkg){
        // Updates can invalidate a recent task's ID or launch activity. Never reuse its component here.
        try {
            Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);
            if(intent==null){ feedback="App is unavailable or has no launchable screen. Your Dock shortcut has been kept."; updateStatus(); return; }
            int screen=DisplayResolver.dock(DisplayResolver.screens(this),prefs().getString(DisplayResolver.DOCK_SCREEN,DisplayResolver.SAME),prefs().getString(DisplayResolver.TOP_DISPLAY,DisplayResolver.MAIN));
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),DisplayResolver.on(screen)); opened(screen);
        } catch(RuntimeException denied){ feedback="Android could not open "+launchLabel(pkg)+". Your Dock shortcut has been kept."; updateStatus(); }
    }
    private void pin(String pkg){
        if(!QuickAccess.read(prefs()).contains(pkg)&&getPackageManager().getLaunchIntentForPackage(pkg)==null){ feedback="This app has no launchable shortcut"; updateStatus(); return; }
        boolean adding=!QuickAccess.read(prefs()).contains(pkg);if(adding&&QuickAccess.read(prefs()).size()>=QuickAccess.limit(prefs())){showInline("Dock limit: "+QuickAccess.limit(prefs())+" apps. Remove one first.");return;}if(!adding)rememberDock();else discardDockUndo(); QuickAccess.toggle(prefs(),pkg); if(adding) Toast.makeText(this,launchLabel(pkg)+" added to Dock",Toast.LENGTH_SHORT).show(); renderDock(); updatePickerRail();addUndoBar();
    }
    private void choice(String title,String[] labels,int selected,java.util.function.IntConsumer picked){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(14),dp(10),dp(14),dp(10));panel.setBackground(ramSurface());text(panel,title,18,false);List<Button> choices=new ArrayList<>();int[] cursor={Math.max(0,selected)};
        PopupWindow popup=new PopupWindow(panel,dp(Math.min(440,getResources().getConfiguration().screenWidthDp-32)),-2,true);protectionPopup=popup;
        for(int i=0;i<labels.length;i++){final int index=i;Button option=button(panel,labels[i],()->{popup.dismiss();picked.accept(index);});option.setSelected(i==selected);option.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(44)));option.setOnTouchListener((v,event)->{if(event.getActionMasked()==MotionEvent.ACTION_DOWN){setInputMode(false);v.setFocusableInTouchMode(false);for(Button item:choices)item.setActivated(false);}return false;});choices.add(option);}
        popup.setBackgroundDrawable(ramSurface());popup.setOutsideTouchable(true);popup.setOnDismissListener(()->{controls.removeAll(choices);if(protectionPopup==popup)protectionPopup=null;});
        View.OnKeyListener keys=(v,key,e)->{setInputMode(true);if(e.getAction()!=0)return true;if(key==ControllerBindings.code(prefs(),"exit")||key==KeyEvent.KEYCODE_BACK){popup.dismiss();return true;}if(key==ControllerBindings.code(prefs(),"open")||key==23){choices.get(cursor[0]).performClick();return true;}int delta=key==19||key==21?-1:key==20||key==22?1:0;cursor[0]=Math.max(0,Math.min(choices.size()-1,cursor[0]+delta));for(int i=0;i<choices.size();i++)choices.get(i).setActivated(i==cursor[0]);return true;};
        panel.setOnKeyListener(keys);for(Button option:choices)option.setOnKeyListener(keys);panel.setFocusableInTouchMode(true);popup.showAtLocation(root,Gravity.CENTER,0,0);panel.requestFocus();if(controllerMode)choices.get(cursor[0]).setActivated(true);
        panel.setOnGenericMotionListener(new View.OnGenericMotionListener(){int direction;public boolean onGenericMotion(View v,MotionEvent e){float y=e.getAxisValue(MotionEvent.AXIS_HAT_Y);if(Math.abs(y)<.55f)y=e.getAxisValue(MotionEvent.AXIS_Y);int next=y>.55?1:y<-.55?-1:0;if(next!=0&&next!=direction){cursor[0]=Math.max(0,Math.min(choices.size()-1,cursor[0]+next));for(int i=0;i<choices.size();i++)choices.get(i).setActivated(i==cursor[0]);}direction=next;return true;}});
    }
    private void dockOptions(String pkg){
        choice("Dock",new String[]{"Open "+launchLabel(pkg),"Move left","Move right","Remove from Dock"},-1,index->{ if(index==0){ launchFavorite(pkg); return; } List<String> order=QuickAccess.displayOrder(prefs(),QuickAccess.read(prefs())); int position=order.indexOf(pkg); if(index==3){rememberDock();order.remove(pkg);} else order=QuickAccess.move(order,pkg,position+(index==1?-1:1)); QuickAccess.saveDisplayOrder(prefs(),order); dockIndex=Math.max(0,order.indexOf(pkg)); renderDock();addUndoBar(); });
    }
    private void dockStylePage(){
        boolean icons=page==Page.DOCKLOOK;
        formPage(icons?"Icons":"Dock / Background");LinearLayout heading=(LinearLayout)root.getChildAt(0);heading.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(44)));compactButton((Button)heading.getChildAt(1));
        LinearLayout shell=(LinearLayout)formMain.getParent();shell.removeAllViews();shell.setOrientation(LinearLayout.VERTICAL);DockOptionsGrid grid=new DockOptionsGrid(this);grid.setTag("dockOptionsGrid");grid.sectionColor(theme.surface);if(getResources().getConfiguration().fontScale>1.25){ScrollView accessible=new ScrollView(this);shell.addView(accessible,new LinearLayout.LayoutParams(-1,-1));accessible.addView(grid,new ScrollView.LayoutParams(-1,-2));}else shell.addView(grid,new LinearLayout.LayoutParams(-1,-1));LinearLayout[] columns=new LinearLayout[2];for(int i=0;i<2;i++){columns[i]=new LinearLayout(this);columns[i].setOrientation(LinearLayout.VERTICAL);columns[i].setGravity(Gravity.TOP);columns[i].setPadding(dp(compactDock()?8:12),dp(compactDock()?6:10),dp(compactDock()?8:12),dp(compactDock()?6:10));grid.addView(columns[i]);}formMain=columns[0];formInfo=columns[1];
        if(icons){sizeStepper(columns[0],true);View breathing=new View(this);columns[0].addView(breathing,new LinearLayout.LayoutParams(1,dp(compactDock()?4:12)));shapeOptions(columns[0],true);iconLookControls(columns[1],true);}else{
        dockLabel(columns[0],"Dock Layout");OptionGrid layouts=new OptionGrid(this,3,optionHeight(compactDock()?36:88,2),dp(3));columns[0].addView(layouts,new LinearLayout.LayoutParams(-1,-2));String[] labels={"Thumb corners","Floating","Shelf"},keys={"thumb","floating","shelf"};for(int i=0;i<keys.length;i++){String key=keys[i],label=labels[i];Button option=button(columns[0],"",()->{prefs().edit().putString("dockStyle",key).apply();show(Page.DOCKSTYLE);});columns[0].removeView(option);previewButton(option,new DockStyleIcon(key,theme.text),label);option.setForeground(new CaptionedPreview(new DockStyleIcon(key,theme.text),key.equals("thumb")?"Thumb\nCorners":label,theme.text,getResources().getDisplayMetrics().density,compactDock()).fontScale(getResources().getConfiguration().fontScale));option.setSelected(key.equals(prefs().getString("dockStyle","thumb")));dockStyleChoices.add(option);layouts.addView(option);}
        if("thumb".equals(prefs().getString("dockStyle","thumb"))){Button swap=button(columns[0],"",()->{prefs().edit().putBoolean("dockSwapSides",!prefs().getBoolean("dockSwapSides",false)).apply();if(previewLeft>=0){int left=previewLeft;previewLeft=previewRight;previewRight=left;}show(Page.DOCKSTYLE);});previewButton(swap,new ActionGlyph("switch",theme.text),"Swap Dock sides");swap.setTooltipText("Swap sides");swap.setForeground(new InlineAction("Swap sides","switch",theme.text,getResources().getDisplayMetrics().density));LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(compactDock()?116:136),dp(compactDock()?24:32));size.gravity=Gravity.CENTER_HORIZONTAL;size.topMargin=dp(2);size.bottomMargin=dp(2);swap.setLayoutParams(size);}
        sizeStepper(columns[0],false);
        LinearLayout colorHeading=row(columns[1]);TextView colorTitle=dockLabel(colorHeading,"Background Color");colorTitle.setTag("dockColorTitle");colorTitle.setLayoutParams(new LinearLayout.LayoutParams(0,dockLabelHeight(),1));TextView colorName=dockLabel(colorHeading,"");colorName.setTextSize(10);colorName.setGravity(Gravity.END);colorName.setLayoutParams(new LinearLayout.LayoutParams(-2,dockLabelHeight()));colorName.setTag("dockColorName");OptionGrid palette=new OptionGrid(this,5,dp(compactDock()?22:44),dp(3));columns[1].addView(palette,new LinearLayout.LayoutParams(-1,-2));for(String key:QuickAccess.BACKGROUND_KEYS){Button swatch=button(columns[1],"",()->{prefs().edit().putString("dockBackground",key).apply();show(Page.DOCKSTYLE);});columns[1].removeView(swatch);int color=key.equals("theme")?theme.surface:key.equals("none")?Color.TRANSPARENT:key.equals("black")?Color.BLACK:key.equals("graphite")?Color.rgb(104,111,124):DeckTheme.accentColor(key);swatch.setTag("dockBackground:"+key);swatch.setContentDescription((key.equals("theme")?"Follow theme":key)+" Dock background");swatch.setTooltipText(swatch.getContentDescription());swatch.setCompoundDrawables(null,null,null,null);swatch.setMinHeight(0);swatch.setMinimumHeight(0);swatch.setPadding(0,0,0,0);swatch.setBackground(new DockColorSwatch(color,theme.surface,theme.accent,key.equals("none"),key.equals("theme"),getResources().getDisplayMetrics().density));swatch.setSelected(key.equals(prefs().getString("dockBackground","theme")));colorDots.add(swatch);palette.addView(swatch);String name=key.equals("theme")?"Theme":key.equals("none")?"None":Character.toUpperCase(key.charAt(0))+key.substring(1);swatch.setOnFocusChangeListener((v,focus)->colorName.setText(focus?"Focus: "+name:""));swatch.setOnHoverListener((v,e)->{colorName.setText(e.getActionMasked()==MotionEvent.ACTION_HOVER_ENTER?"Focus: "+name:"");return false;});}
        if(!"none".equals(prefs().getString("dockBackground","theme")))shapeOptions(columns[1],false);
        }addDockPreview();
    }
    private int optionHeight(int base,int rows){return dp(base+(int)Math.ceil(Math.max(0,getResources().getConfiguration().fontScale-1)*13*rows));}
    private boolean compactDock(){return getResources().getConfiguration().screenHeightDp<420;}
    private int dockLabelHeight(){return dp((int)Math.ceil((compactDock()?14:20)*getResources().getConfiguration().fontScale));}
    private int visualHeight(){return dp(compactDock()?32:44);}
    private TextView dockLabel(LinearLayout parent,String value){TextView label=text(parent,value,11,false);label.setTypeface(null,Typeface.BOLD);label.setPadding(0,0,0,0);label.setSingleLine(true);label.setLayoutParams(new LinearLayout.LayoutParams(-1,dockLabelHeight()));return label;}
    private void dockControl(Button button,int height){if(height==30&&!compactDock())height=44;button.setMinHeight(0);button.setMinimumHeight(0);button.setTextSize(11);button.setPadding(dp(6),0,dp(6),0);if(button.getBackground() instanceof InsetDrawable)button.setBackground(((InsetDrawable)button.getBackground()).getDrawable());LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,dp(height));size.bottomMargin=dp(3);button.setLayoutParams(size);}
    private void previewButton(Button button,Drawable artwork,String description){button.setStateListAnimator(null);button.setBackground(new ChoiceSurface(theme,getResources().getDisplayMetrics().density));button.setText("");button.setCompoundDrawables(null,null,null,null);button.setForeground(new CenteredGlyph(artwork,dp(compactDock()?28:36),dp(compactDock()?28:36)));button.setForegroundGravity(Gravity.FILL);button.setContentDescription(description);button.setTooltipText(description);button.setMinHeight(0);button.setMinimumHeight(0);button.setPadding(0,0,0,0);if(button.getBackground() instanceof InsetDrawable)button.setBackground(((InsetDrawable)button.getBackground()).getDrawable());}
    private Drawable sampleAppIcon(){List<String> saved=QuickAccess.read(prefs());String name=!saved.isEmpty()?saved.get(0):entryTask!=null?entryTask.optString("package"):previewApps!=null&&!previewApps.isEmpty()?previewApps.get(0):"com.android.settings";return appIcon(name);}
    private void shapeOptions(LinearLayout parent,boolean icons){Page destination=page;dockLabel(parent,icons?"Icon Shape":"Background Shape");String key=icons?"dockIconShape":"dockBackgroundShape";String[] shapes=icons?new String[]{"round","square","squircle"}:new String[]{"rounded","round","square","squircle"};OptionGrid row=new OptionGrid(this,getResources().getConfiguration().fontScale>1.5?2:shapes.length,optionHeight(compactDock()?36:80,1),dp(3));parent.addView(row,new LinearLayout.LayoutParams(-1,-2));for(String shape:shapes){Button choice=button(parent,"",()->{prefs().edit().putString(key,shape).apply();show(destination);});parent.removeView(choice);choice.setSelected(shape.equals(prefs().getString(key,icons?"round":"rounded")));previewButton(choice,new PreviewOption(sampleAppIcon(),theme,icons?"icon":"background",shape,prefs().getString("dockIconShape","round"),prefs().getString("dockBackgroundShape","rounded")),(icons?"Icon":"Background")+" shape: "+shape);choice.setForeground(new CaptionedPreview(new PreviewOption(sampleAppIcon(),theme,icons?"icon":"background",shape,prefs().getString("dockIconShape","round"),prefs().getString("dockBackgroundShape","rounded")),shape.equals("square")?(icons?"Squared":"Square"):shape.equals("round")?"Round":shape.equals("rounded")?"Rounded":"Squircle",theme.text,getResources().getDisplayMetrics().density,compactDock()).fontScale(getResources().getConfiguration().fontScale));choice.setTag("visual:"+(icons?"icon":"background")+":"+shape);row.addView(choice);}}
    private boolean dockConfig(Page value){return value==Page.DOCKSTYLE||value==Page.DOCKLOOK;}
    private void sizeStepper(LinearLayout parent,boolean icons){
        Page destination=page;dockLabel(parent,icons?"Icon Size":"Dock Size");LinearLayout line=row(parent);line.setGravity(Gravity.CENTER);line.setTag(icons?"iconSizeStepper":"dockSizeStepper");line.setLayoutParams(new LinearLayout.LayoutParams(dp(compactDock()?132:180),optionHeight(compactDock()?24:36,1)));
        for(int delta:new int[]{-10,10}){if(delta>0){TextView value=text(line,(icons?QuickAccess.iconSize(prefs()):QuickAccess.size(prefs()))+"%",12,false);value.setGravity(Gravity.CENTER);value.setPadding(0,0,0,0);value.setLayoutParams(new LinearLayout.LayoutParams(0,optionHeight(compactDock()?24:36,1),1));}
            Button option=button(line,"",()->{String key=icons?"dockIconSize":"dockSize";int current=icons?QuickAccess.iconSize(prefs()):QuickAccess.size(prefs());prefs().edit().putInt(key,Math.max(50,Math.min(160,current+delta))).apply();show(destination);});previewButton(option,new ActionGlyph(delta<0?"minus":"plus",theme.text),(delta<0?"Decrease ":"Increase ")+(icons?"icon size":"Dock size"));option.setForeground(new CenteredGlyph(new ActionGlyph(delta<0?"minus":"plus",theme.text),dp(14),dp(14)));LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(compactDock()?26:36),optionHeight(compactDock()?24:36,1));size.setMargins(0,0,0,0);option.setLayoutParams(size);int current=icons?QuickAccess.iconSize(prefs()):QuickAccess.size(prefs());option.setEnabled(delta<0?current>50:current<160);option.setAlpha(option.isEnabled()?1:.4f);dockSizeControls.add(option);}
    }
    private String previewHint(){return controllerMode?"Live preview · Preview apps only":"Live preview · Drag Dock apps on the main screen to reorder";}
    private void addDockPreview(){
        boolean thumb="thumb".equals(prefs().getString("dockStyle","thumb"));LinearLayout counts=row(root);counts.setTag("dockPreviewControls");counts.setClipChildren(false);counts.setClipToPadding(false);counts.setPadding(0,dp(2),0,dp(2));LinearLayout.LayoutParams countSize=new LinearLayout.LayoutParams(-1,-2);countSize.topMargin=dp(8);countSize.bottomMargin=dp(8);counts.setLayoutParams(countSize);
        previewMinus=button(counts,"− Apps",()->changePreview(-1,true));previewMinus.setContentDescription(thumb?"Remove preview app from left":"Remove preview app");
        previewPlus=button(counts,"Apps +",()->changePreview(1,true));previewPlus.setContentDescription(thumb?"Add preview app on left":"Add preview app");
        TextView space=smallNote(counts,previewHint());space.setTag("dockPreviewHint");space.setGravity(Gravity.CENTER);space.setPadding(0,0,0,0);space.setTextSize(10);space.setLayoutParams(new LinearLayout.LayoutParams(0,dp(28),1));previewRightMinus=null;previewRightPlus=null;
        if(thumb){previewRightMinus=button(counts,"− Apps",()->changePreview(-1,false));previewRightMinus.setContentDescription("Remove preview app from right");previewRightPlus=button(counts,"Apps +",()->changePreview(1,false));previewRightPlus.setContentDescription("Add preview app on right");}
        for(Button count:new Button[]{previewMinus,previewPlus,previewRightMinus,previewRightPlus})if(count!=null){count.setText(R.string.preview_apps);dockControl(count,compactDock()?32:40);count.setStateListAnimator(null);count.setElevation(0);count.setTranslationZ(0);((LinearLayout.LayoutParams)count.getLayoutParams()).bottomMargin=0;count.getLayoutParams().width=dp(62);((LinearLayout.LayoutParams)count.getLayoutParams()).rightMargin=count==previewMinus||count==previewRightMinus?dp(8):0;}dockPreview(root);
    }
    private String lookCaption(String mode){return mode.equals("original")?"Normal":mode.equals("mono")?"Black and\nWhite":mode.equals("accent")?"Accent\nColor":"Glass";}
    private void iconLookControls(LinearLayout parent,boolean dockIcons){
        String key=dockIcons?"dockIconLook":"taskIconLook";Page destination=page;TextView title=dockLabel(parent,dockIcons?"Icon Style":"App icon style");if(!dockIcons){((LinearLayout.LayoutParams)title.getLayoutParams()).topMargin=dp(8);title.setTag("appIconStyleTitle");}OptionGrid choices=new OptionGrid(this,dockIcons||getResources().getConfiguration().fontScale>1.25?2:4,optionHeight(compactDock()?56:(dockIcons?100:96),2),dp(3));parent.addView(choices,new LinearLayout.LayoutParams(-1,-2));for(String mode:new String[]{"original","mono","accent","glass"}){Button choice=button(parent,"",()->{prefs().edit().putString(key,mode).apply();show(destination);});parent.removeView(choice);previewButton(choice,new PreviewOption(sampleAppIcon(),theme,"look",mode,"round","rounded"),(dockIcons?"Dock":"Task")+" icon look: "+mode);choice.setForeground(new CaptionedPreview(new PreviewOption(sampleAppIcon(),theme,"look",mode,"round","rounded"),lookCaption(mode),theme.text,getResources().getDisplayMetrics().density,compactDock()).fontScale(getResources().getConfiguration().fontScale));choice.setSelected(mode.equals(prefs().getString(key,"original")));choice.setTag("visual:look:"+mode);choices.addView(choice);}
    }
    private void refreshVisualSamples(){for(Button option:controls)if(option.getTag() instanceof String&&((String)option.getTag()).startsWith("visual:")){String[] spec=((String)option.getTag()).split(":");Drawable art=new PreviewOption(sampleAppIcon(),theme,spec[1],spec[2],prefs().getString("dockIconShape","round"),prefs().getString("dockBackgroundShape","rounded"));String caption=spec[1].equals("look")?lookCaption(spec[2]):spec[2].equals("square")?(spec[1].equals("icon")?"Squared":"Square"):spec[2].equals("round")?"Round":spec[2].equals("rounded")?"Rounded":"Squircle";option.setForeground(new CaptionedPreview(art,caption,theme.text,getResources().getDisplayMetrics().density,compactDock()).fontScale(getResources().getConfiguration().fontScale));}}

    private void dockBehaviorPage(){
        formPage("Dock behavior");behaviorToggle("always","Always show Dock","eye",!"focus".equals(prefs().getString("dockBehavior","always")),()->prefs().edit().putString("dockBehavior","focus".equals(prefs().getString("dockBehavior","always"))?"always":"focus").apply());behaviorToggle("magnify","Magnify focused icons","search",prefs().getBoolean("dockMagnify",true),()->prefs().edit().putBoolean("dockMagnify",!prefs().getBoolean("dockMagnify",true)).apply());behaviorToggle("indicators","Running indicators","activity",prefs().getBoolean("dockIndicators",true),()->prefs().edit().putBoolean("dockIndicators",!prefs().getBoolean("dockIndicators",true)).apply());
        if(DisplayResolver.dualScreen(this)){ behaviorToggle("dockSwipe","Swipe to pick a screen","switch",prefs().getBoolean("dockSwipe",true),()->prefs().edit().putBoolean("dockSwipe",!prefs().getBoolean("dockSwipe",true)).apply());
            screenChoice(formMain,Page.DOCKBEHAVIOR,"Open Dock apps on",DisplayResolver.DOCK_SCREEN,DisplayResolver.SAME,new String[]{DisplayResolver.SAME,DisplayResolver.TOP,DisplayResolver.BOTTOM},new String[]{"Same as TaskDeck","Top","Bottom"}); }
        dockBehaviorTitle=text(formInfo,"",20,false);dockBehaviorHelp=note(formInfo,"");updateBehaviorHelp(behaviorKey);
    }
    private void behaviorToggle(String key,String label,String glyph,boolean enabled,Runnable change){toggle(formMain,label,enabled,()->{behaviorKey=key;change.run();show(Page.DOCKBEHAVIOR);});Button option=(Button)formMain.getChildAt(formMain.getChildCount()-1);behaviorKeys.put(option,key);Drawable icon=new ActionGlyph(glyph,option.getCurrentTextColor());icon.setBounds(0,0,dp(18),dp(18));option.setCompoundDrawables(icon,null,null,null);option.setCompoundDrawablePadding(dp(8));option.setOnFocusChangeListener((v,focused)->{if(focused)updateBehaviorHelp(key);});option.setOnHoverListener((v,event)->{if(event.getActionMasked()==MotionEvent.ACTION_HOVER_ENTER||event.getActionMasked()==MotionEvent.ACTION_HOVER_MOVE)updateBehaviorHelp(key);return false;});}
    private void updateBehaviorHelp(String key){behaviorKey=key;if(dockBehaviorHelp==null)return;String title=key.equals("magnify")?"Magnify focused icons":key.equals("indicators")?"Running indicators":key.equals("dockSwipe")?"Swipe to pick a screen":"Always show Dock";dockBehaviorTitle.setText(title);dockBehaviorHelp.setText(key.equals("dockSwipe")?"Swipe a Dock icon up to open it on the top screen, or down for the bottom screen. If it is running on the other screen, it moves there. Tapping uses Open Dock apps on; apps that are already running reopen on their own screen.":key.equals("magnify")?"Enlarge the selected icon slightly while navigating with the controller or hovering. The box stays fixed and reserves space for this effect.":key.equals("indicators")?"Show a small dot below apps with a reported running process. Green marks the app used before TaskDeck. A recent task alone does not prove an app is running.":"Keep Dock visible on the main screen. When off, navigate down to reveal it or touch its handle; leaving Dock collapses it again.");}
    private void showPicker(){
        if(page!=Page.PICKER) pickerReturn=page==Page.APPS?Page.APPS:Page.SETTINGS; pickerApps=null; pickerPage=0; pickerQuery=""; show(Page.PICKER);
        loadPickerApps();
    }
    private void loadPickerApps(){
        app.requestMemory("Installed apps",5000,()->{ Map<String,JSONObject> launchers=new TreeMap<>(); Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for(android.content.pm.ResolveInfo info:getPackageManager().queryIntentActivities(launcher,0)) if(info.activityInfo!=null&&!getPackageName().equals(info.activityInfo.packageName)) launchers.put(info.activityInfo.packageName,new JSONObject().put("package",info.activityInfo.packageName).put("label",info.loadLabel(getPackageManager()).toString())); return new JSONObject().put("apps",new JSONArray(launchers.values()));
        },result->{ if(!pickerActive()||isDestroyed()) return; boolean initial=pickerApps==null;pickerApps=new ArrayList<>(); JSONArray values=result.optJSONArray("apps"); if(values!=null) for(int i=0;i<values.length();i++) if(values.optJSONObject(i)!=null) pickerApps.add(values.optJSONObject(i)); pickerApps.sort((a,b)->String.CASE_INSENSITIVE_ORDER.compare(a.optString("label"),b.optString("label"))); if(initial&&!pickerApps.isEmpty()&&android.animation.ValueAnimator.areAnimatorsEnabled())pickerRows.setAlpha(0);fillPicker();if(initial&&!pickerApps.isEmpty()&&android.animation.ValueAnimator.areAnimatorsEnabled()){LinearLayout rows=pickerRows;int serial=++pickerAnimationSerial;rows.post(()->{if(rows==pickerRows&&pickerActive()&&serial==pickerAnimationSerial)rows.animate().alpha(1).setDuration(220).start();});} if(result.has("error")){ feedback=result.optString("error"); updateStatus(); } });
    }
    private boolean pickerActive(){return page==Page.PICKER||page==Page.SETUP&&setupStep==5;}
    private void pickerPage(){ buildPicker(false); }
    private void buildPicker(boolean protection){
        setupProtection=protection;
        if(!protection){LinearLayout heading=row(root);TextView title=text(heading,"Add apps to Dock",20,false);title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));button(heading,"Back",this::back);}
        LinearLayout search=row(root);pickerSearch=new EditText(this);pickerSearch.setSingleLine(true);pickerSearch.setTextSize(14);pickerSearch.setTextColor(theme.text);pickerSearch.setHintTextColor(theme.muted);pickerSearch.setHint("Search apps");pickerSearch.setContentDescription("Search apps");pickerSearch.setText(pickerQuery);search.addView(pickerSearch,new LinearLayout.LayoutParams(0,dp(40),1));
        pickerSearchButton=compactButton(button(search,"Search",()->{pickerSearch.requestFocus();getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(pickerSearch,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}));
        pickerClearQuery=compactButton(button(search,"Clear search",()->{pickerSearch.setText("");pickerQuery="";fillPicker();if(controllerMode)focusControl(controls.indexOf(pickerOptions.isEmpty()?pickerSearchButton:pickerOptions.get(0)));}));pickerClearQuery.setContentDescription("Clear search");
        pickerClearDock=compactButton(button(search,protection?"Unlock all":"Clear Dock",()->{if(protection)prefs().edit().putStringSet("protectedApps",new HashSet<>()).apply();else{rememberDock();List<String> saved=QuickAccess.read(prefs());QuickAccess.save(prefs(),saved.size()>QuickAccess.limit(prefs())?saved.subList(0,QuickAccess.limit(prefs())):new ArrayList<>());}fillPicker();addUndoBar();}));
        LinearLayout body=row(root);body.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));pickerRows=new LinearLayout(this);pickerRows.setOrientation(LinearLayout.VERTICAL);body.addView(pickerRows,new LinearLayout.LayoutParams(0,-1,1));pickerRail=new LinearLayout(this);pickerRail.setOrientation(LinearLayout.VERTICAL);LinearLayout railColumn=new LinearLayout(this);railColumn.setOrientation(LinearLayout.VERTICAL);body.addView(railColumn,new LinearLayout.LayoutParams(dp(44),-1));pickerCount=text(railColumn,"",9,true);pickerCount.setGravity(Gravity.CENTER);pickerCount.setPadding(0,0,0,0);pickerCount.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(18)));pickerRailScroll=new ScrollView(this);pickerRailScroll.setFillViewport(false);railColumn.addView(pickerRailScroll,new LinearLayout.LayoutParams(-1,0,1));pickerRailScroll.addView(pickerRail,new ScrollView.LayoutParams(-1,-2));pickerRail.setContentDescription(protection?"Locked apps":"Apps in Dock");
        if(protection){pickerPrevious=new Button(this);pickerNext=new Button(this);pickerPrevious.setOnClickListener(v->pickerTurn(-1));pickerNext.setOnClickListener(v->pickerTurn(1));protectionEdge=new TextView(this);protectionEdge.setTextSize(28);protectionEdge.setTextColor(theme.accent);protectionEdge.setGravity(Gravity.CENTER);protectionEdge.setContentDescription("Swipe apps or move the D-pad at an edge to change page");body.addView(protectionEdge,new LinearLayout.LayoutParams(dp(24),-1));}
        else{LinearLayout nav=row(root);pickerPrevious=pagingButton(nav,"page_previous","Previous",()->pickerTurn(-1));View spacer=new View(this);nav.addView(spacer,new LinearLayout.LayoutParams(0,1,1));pickerNext=pagingButton(nav,"page_next","Next",()->pickerTurn(1));}pagePrevious=pickerPrevious;pageNext=pickerNext;
        pickerOptions.clear();fillPicker();pickerSearch.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence v,int a,int c,int f){}public void onTextChanged(CharSequence v,int a,int b,int c){pickerQuery=v.toString();pickerPage=0;fillPicker();}public void afterTextChanged(android.text.Editable e){}});
    }
    private void pickerTurn(int direction){if(direction<0&&pickerPage==0||direction>0&&(pickerNext==null||!pickerNext.isEnabled()))return;pickerPage+=direction;controlIndex=-1;if(pickerActive()){pickerRows.animate().cancel();pickerRows.setTranslationX(0);pickerRows.setAlpha(1);fillPicker();if(android.animation.ValueAnimator.areAnimatorsEnabled()){final LinearLayout rows=pickerRows;final int serial=++pickerAnimationSerial;rows.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){public boolean onPreDraw(){if(rows.getViewTreeObserver().isAlive())rows.getViewTreeObserver().removeOnPreDrawListener(this);if(serial==pickerAnimationSerial&&rows==pickerRows&&pickerActive()){rows.setTranslationX(direction*dp(12));rows.setAlpha(.65f);rows.animate().translationX(0).alpha(1).setDuration(360).setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).start();}return true;}});}}else show(Page.PICKER);}
    private void updatePickerRail(){
        if(pickerRail==null||!pickerActive())return;pickerRail.removeAllViews();List<String> names=setupProtection?new ArrayList<>(protectedApps()):QuickAccess.displayOrder(prefs(),QuickAccess.read(prefs()));
        if(pickerCount!=null)pickerCount.setText(setupProtection?Integer.toString(names.size()):getString(R.string.dock_count,names.size(),QuickAccess.limit(prefs())));if(pickerClearDock!=null&&!setupProtection)pickerClearDock.setText(names.size()>QuickAccess.limit(prefs())?"Trim to "+QuickAccess.limit(prefs()):"Clear Dock");
        for(String pkg:names){ImageView icon=new ImageView(this);icon.setImageDrawable(appIcon(pkg));icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setPadding(dp(4),dp(2),dp(4),dp(2));icon.setContentDescription(launchLabel(pkg));icon.setTooltipText(launchLabel(pkg));pickerRail.addView(icon,new LinearLayout.LayoutParams(-1,dp(28)));}
    }
    private void fillPicker(){
        if(pickerRows==null||!pickerActive())return;boolean editing=pickerSearch.hasFocus();controls.removeAll(pickerOptions);pickerOptions.clear();pickerRows.removeAllViews();List<JSONObject> filtered=new ArrayList<>();if(pickerApps!=null)for(JSONObject item:pickerApps)if(item.optString("label").toLowerCase(Locale.ROOT).contains(pickerQuery.toLowerCase(Locale.ROOT)))filtered.add(item);
        filtered.sort((a,b)->String.CASE_INSENSITIVE_ORDER.compare(a.optString("label"),b.optString("label")));int count=filtered.size();pickerPage=Math.max(0,Math.min(pickerPage,Math.max(0,(count-1)/8)));int insert=setupProtection?(setupPrevious!=null&&controls.contains(setupPrevious)?controls.indexOf(setupPrevious):controls.size()):controls.indexOf(pickerPrevious);if(count==0)note(pickerRows,pickerApps==null?"Loading apps…":"No apps found");LinearLayout line=null;
        for(int slot=0;slot<8;slot++){
            if(slot%4==0){line=new LinearLayout(this);pickerRows.addView(line,new LinearLayout.LayoutParams(-1,0,1));}
            int index=pickerPage*8+slot;if(index>=count){line.addView(new View(this),new LinearLayout.LayoutParams(0,-1,1));continue;}JSONObject item=filtered.get(index);String pkg=item.optString("package"),name=item.optString("label");
            Button option=button(line,name,()->{if(setupProtection){Set<String> locks=protectedApps();if(!locks.remove(pkg))locks.add(pkg);prefs().edit().putStringSet("protectedApps",locks).apply();}else pin(pkg);for(Button row:pickerOptions){boolean selected=setupProtection?protectedApps().contains((String)row.getTag()):QuickAccess.read(prefs()).contains((String)row.getTag());row.setSelected(selected);row.setContentDescription(row.getText()+(selected?", selected":", not selected"));}updatePickerRail();if(!setupProtection){for(Button row:pickerOptions)row.setAlpha(QuickAccess.read(prefs()).contains((String)row.getTag())||QuickAccess.read(prefs()).size()<QuickAccess.limit(prefs())?1:.5f);}});line.removeView(option);option.setCompoundDrawables(null,null,null,null);option.setTag(pkg);option.setTooltipText(name);option.setEllipsize(android.text.TextUtils.TruncateAt.END);AppPickerTile tile=new AppPickerTile(this,option,appIcon(pkg));LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-1,1);size.setMargins(dp(3),dp(3),dp(3),dp(3));line.addView(tile,size);option.setSelected(setupProtection?protectedApps().contains(pkg):QuickAccess.read(prefs()).contains(pkg));option.setAlpha(setupProtection||QuickAccess.read(prefs()).contains(pkg)||QuickAccess.read(prefs()).size()<QuickAccess.limit(prefs())?1:.5f);controls.remove(option);controls.add(insert++,option);pickerOptions.add(option);
        }
        pickerPrevious.setEnabled(pickerPage>0);pickerNext.setEnabled((pickerPage+1)*8<count);if(setupProtection&&protectionEdge!=null)protectionEdge.setText(pickerNext.isEnabled()?"›":pickerPrevious.isEnabled()?"‹":"");updatePickerRail();if(editing){pickerSearch.requestFocus();controlIndex=-1;}else if(controllerMode&&!pickerOptions.isEmpty())focusControl(controls.indexOf(pickerOptions.get(0)));else if(controllerMode)focusControl(controls.indexOf(pickerClearQuery));
    }
    private void dockPreview(LinearLayout parent){
        previewHost=new LinearLayout(this); previewHost.setOrientation(LinearLayout.VERTICAL); previewHost.setContentDescription("Live dock preview"); parent.addView(previewHost,new LinearLayout.LayoutParams(-1,-2));
        if(previewApps!=null){ renderPreview(); return; }
        for(Button sample:new Button[]{previewMinus,previewPlus,previewRightMinus,previewRightPlus})if(sample!=null){sample.setEnabled(false);sample.setAlpha(.4f);}
        app.requestMemory("Preview apps",5000,()->{ Map<String,String> installed=new TreeMap<>(); Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER); for(android.content.pm.ResolveInfo info:getPackageManager().queryIntentActivities(intent,0)) if(info.activityInfo!=null) installed.put(info.activityInfo.packageName,info.loadLabel(getPackageManager()).toString()); List<String> keys=new ArrayList<>(installed.keySet()); keys.sort((a,b)->String.CASE_INSENSITIVE_ORDER.compare(installed.get(a),installed.get(b)));List<String> ordered=new ArrayList<>(QuickAccess.read(prefs()));for(String key:keys)if(!ordered.contains(key))ordered.add(key);return new JSONObject().put("packages",new JSONArray(ordered)); },result->{
            if(isDestroyed()) return; previewApps=new ArrayList<>(); JSONArray values=result.optJSONArray("packages"); if(values!=null) for(int i=0;i<values.length();i++) previewApps.add(values.optString(i)); if(dockConfig(page)) renderPreview();
        });
    }
    private void changePreview(int delta,boolean left){if(previewApps==null)return;if(delta>0&&previewCount>=Math.min(previewApps.size(),QuickAccess.limit(prefs()))||delta<0&&previewCount<=1)return;if("thumb".equals(prefs().getString("dockStyle","thumb"))){if(left)previewLeft=Math.max(0,previewLeft+delta);else previewRight=Math.max(0,previewRight+delta);previewCount=previewLeft+previewRight;}else previewCount+=delta;renderPreview();}
    private List<String> previewPackages(){
        if(!"thumb".equals(prefs().getString("dockStyle","thumb")))return new ArrayList<>(previewApps.subList(0,previewCount));
        List<String> visibleSaved=QuickAccess.read(prefs());if(visibleSaved.size()>QuickAccess.limit(prefs()))visibleSaved=new ArrayList<>(visibleSaved.subList(0,QuickAccess.limit(prefs())));List<String> saved=QuickAccess.displayOrder(prefs(),visibleSaved);int split=QuickAccess.leftCount(prefs(),saved.size());List<String> left=new ArrayList<>(saved.subList(0,Math.min(split,previewLeft))),right=new ArrayList<>(saved.subList(split,split+Math.min(saved.size()-split,previewRight)));List<String> pool=new ArrayList<>();for(String pkg:previewApps)if(!saved.contains(pkg))pool.add(pkg);for(String pkg:saved)if(!left.contains(pkg)&&!right.contains(pkg))pool.add(pkg);int index=0;while(left.size()<previewLeft&&index<pool.size())left.add(pool.get(index++));while(right.size()<previewRight&&index<pool.size())right.add(pool.get(index++));left.addAll(right);return QuickAccess.storageOrder(prefs(),left);
    }
    private void renderPreview(){
        if(!dockConfig(page)||previewHost==null||previewApps==null) return;
        refreshVisualSamples();previewHost.removeAllViews(); if(previewCount<0) previewCount=Math.max(1,QuickAccess.read(prefs()).size()); previewCount=Math.max(1,Math.min(previewCount,Math.min(previewApps.size(),QuickAccess.limit(prefs()))));
        if(previewLeft<0||previewLeft+previewRight!=previewCount){previewLeft=QuickAccess.leftCount(prefs(),previewCount);previewRight=previewCount-previewLeft;}
        previewMinus.setEnabled(previewCount>1&&(previewRightMinus==null||previewLeft>0));if(previewRightMinus!=null)previewRightMinus.setEnabled(previewCount>1&&previewRight>0);previewPlus.setEnabled(previewCount<Math.min(previewApps.size(),QuickAccess.limit(prefs())));if(previewRightPlus!=null)previewRightPlus.setEnabled(previewCount<Math.min(previewApps.size(),QuickAccess.limit(prefs())));
        for(Button sample:new Button[]{previewMinus,previewPlus,previewRightMinus,previewRightPlus})if(sample!=null)sample.setAlpha(sample.isEnabled()?1:.4f);
        if(controllerMode&&controlIndex>=0&&controlIndex<controls.size()&&!controls.get(controlIndex).isEnabled())focusControl(controlIndex);
        if(previewApps.isEmpty()){ note(previewHost,"No launchable apps available for preview"); return; }
        previewDock=new QuickAccessDock(this,prefs(),new QuickAccessDock.Host(){
            public Drawable icon(String pkg){ return appIcon(pkg); } public String label(String pkg){ return launchLabel(pkg); } public boolean running(String pkg){ return false; } public boolean current(String pkg){ return false; }
            public void launch(String pkg){} public void options(String pkg){} public void add(){} public void changed(){} public void touch(){} public boolean controller(){ return false; }
        }); previewDock.preview(previewPackages());previewDock.previewSplit(previewLeft); previewHost.addView(previewDock,new LinearLayout.LayoutParams(-1,-2)); previewDock.update(theme.mainScreen()); previewDock.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    }
    private void scrollPopup(LinearLayout panel){
        LinearLayout body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(panel.getPaddingLeft(),panel.getPaddingTop(),panel.getPaddingRight(),panel.getPaddingBottom()); panel.setPadding(0,0,0,0);
        while(panel.getChildCount()>0){ View child=panel.getChildAt(0); panel.removeView(child); body.addView(child); } int width=Math.min(dp(400),getResources().getDisplayMetrics().widthPixels-dp(32)); body.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        ScrollView scroll=new ScrollView(this); scroll.addView(body); panel.addView(scroll,new LinearLayout.LayoutParams(-1,Math.min(body.getMeasuredHeight(),getResources().getDisplayMetrics().heightPixels-dp(32))));
    }
    private void finishSetupAnimation(){ if(page!=Page.COMPLETE) return; show(Page.APPS); if(app.backend!=null) refresh(); }

    private GradientDrawable ramSurface(){ GradientDrawable shape=rounded(theme.surface); shape.setStroke(dp(1),theme.raised); return shape; }
    private int sidebarWidth(){ return Math.max(164,Math.min(264,Math.round(getResources().getConfiguration().screenWidthDp*.26f))); }
    private Drawable appIcon(String name){
        Drawable.ConstantState cached=iconCache.get(name); if(cached!=null) return cached.newDrawable(getResources()).mutate();
        Drawable value=null; try { value=getPackageManager().getApplicationIcon(name); if(value!=null)value=value.mutate(); } catch(PackageManager.NameNotFoundException ignored){}
        if(value==null){ value=getDrawable(R.drawable.ic_tasks); if(value!=null){ value=value.mutate(); value.setTint(theme.accent); } }
        if(value!=null&&value.getConstantState()!=null) iconCache.put(name,value.getConstantState()); return value;
    }

    private Button compactButton(Button b){
        b.setMinHeight(dp(36)); b.setMinimumHeight(dp(36)); b.setTextSize(11); b.setPadding(dp(10),dp(4),dp(10),dp(4));
        Drawable background=b.getBackground(); if(background instanceof InsetDrawable) b.setBackground(((InsetDrawable)background).getDrawable());
        LinearLayout.LayoutParams size=(LinearLayout.LayoutParams)b.getLayoutParams(); size.height=dp(36); size.topMargin=0; size.bottomMargin=0; return b;
    }
    private boolean compactToolbar(){return getResources().getConfiguration().screenWidthDp<720;}
    private void dropdownArrow(Button button,int minimum){Drawable arrow=new ActionGlyph("chevronDown",theme.text);arrow.setBounds(0,0,dp(12),dp(12));button.setCompoundDrawables(null,null,arrow,null);button.setCompoundDrawablePadding(dp(12));button.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);button.setMinWidth(dp(compactToolbar()?(minimum==104?68:60):minimum));button.setMinimumWidth(dp(compactToolbar()?(minimum==104?68:60):minimum));}
    private void toolbarSurface(Button button){StateListDrawable states=new StateListDrawable();GradientDrawable focus=new GradientDrawable();focus.setCornerRadius(dp(10));focus.setColor(theme.selected);focus.setStroke(dp(2),theme.accent);states.addState(new int[]{android.R.attr.state_activated},focus);states.addState(new int[]{android.R.attr.state_focused},focus);states.addState(new int[]{android.R.attr.state_pressed},focus);GradientDrawable idle=new GradientDrawable();idle.setCornerRadius(dp(10));idle.setColor(theme.surface);idle.setStroke(dp(1),theme.raised);states.addState(new int[]{},idle);button.setBackground(states);button.setStateListAnimator(null);button.setElevation(0);}
    private void appsPage(){
        LinearLayout header=row(root); header.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        Button refresh=compactButton(button(header,"Refresh",this::refreshOrConnect)); refresh.setText("");refresh.setContentDescription("Refresh");refresh.setTooltipText("Refresh");refresh.setGravity(Gravity.CENTER);refresh.setCompoundDrawables(null,null,null,null);refresh.setForeground(new CenteredGlyph(new ActionGlyph("refresh",theme.text),dp(19),dp(19)));refresh.getLayoutParams().width=dp(compactToolbar()?36:40);toolbarSurface(refresh);tools.add(refresh);
        Button sort=compactButton(button(header,sortCaption(),this::sortMenu));sort.setTag("sortDropdown");sort.setTooltipText("Sort");sort.setContentDescription("Sort apps: "+sortCaption());sort.setCompoundDrawables(null,null,null,null);sort.setPadding(dp(compactToolbar()?8:14),dp(4),dp(compactToolbar()?8:14),dp(4));toolbarSurface(sort);dropdownArrow(sort,104);tools.add(sort);
        Button view=compactButton(button(header,viewCaption(),this::viewMenu));view.setTooltipText("View");view.setContentDescription("App view: "+viewCaption());view.setCompoundDrawables(null,null,null,null);view.setPadding(dp(compactToolbar()?8:14),dp(4),dp(compactToolbar()?8:14),dp(4));toolbarSurface(view);dropdownArrow(view,92);tools.add(view);
        View gap=new View(this);LinearLayout.LayoutParams dividerSize=new LinearLayout.LayoutParams(dp(1),dp(20));dividerSize.leftMargin=dp(compactToolbar()?4:8);dividerSize.rightMargin=dp(compactToolbar()?4:8);header.addView(gap,dividerSize);gap.setContentDescription("Controller actions");
        HorizontalScrollView hints=new HorizontalScrollView(this); hints.setHorizontalScrollBarEnabled(false); hints.setFillViewport(true); header.addView(hints,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout actions=new LinearLayout(this); actions.setGravity(Gravity.CENTER_VERTICAL|Gravity.START); hints.addView(actions);
        controllerButton(actions,"A","Open","open",this::openSelected); controllerButton(actions,"B","Exit","exit",this::exitSwitcher); controllerButton(actions,"X","Close","close",this::closeSelected);
        if(DisplayResolver.dualScreen(this)){ controllerButton(actions,"L2","Swap","swap",this::swapScreens).setContentDescription("Swap screens"); controllerButton(actions,"L1","Move","move",this::moveSelected).setContentDescription("Move to other screen"); } controllerButton(actions,"Y","Close all","all",this::closeAll); controllerButton(actions,"R1","Close all but current","others",this::closeOthers); controllerButton(actions,"Select","Options","options",this::protectSelected);
        View startDivider=new View(this);startDivider.setBackgroundColor(theme.muted);startDivider.setAlpha(.35f);startDivider.setTag("startDivider");LinearLayout.LayoutParams startGap=new LinearLayout.LayoutParams(dp(1),dp(20));startGap.setMargins(dp(compactToolbar()?4:6),0,dp(compactToolbar()?6:10),0);header.addView(startDivider,startGap);
        Button settings=compactButton(button(header,"Settings",()->show(Page.SETTINGS)));settings.setText("");settings.setContentDescription("Settings");settings.setTooltipText("Start: Settings");settings.setCompoundDrawables(null,null,null,null);settings.setForeground(new SettingsHint(theme.text,getResources().getDisplayMetrics().density));settings.setPadding(0,0,0,0);((LinearLayout.LayoutParams)settings.getLayoutParams()).width=dp(compactToolbar()?58:74);toolbarSurface(settings);((StateListDrawable)settings.getBackground()).getStateDrawable(3).setAlpha(0);tools.add(settings);
        LinearLayout stats=row(root); stats.setOrientation(LinearLayout.VERTICAL); status=text(stats,"",11,true); status.setPadding(0,0,0,0); status.setLayoutParams(new LinearLayout.LayoutParams(-1,-2)); compactMemory=text(stats,"",11,true); compactMemory.setPadding(dp(10),dp(8),dp(10),dp(8)); compactMemory.setBackground(ramSurface()); compactMemory.setLayoutParams(new LinearLayout.LayoutParams(-1,-2)); status.setVisibility(View.GONE); status.setMaxLines(1); status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        operationInfo=text(root,"",12,true); operationInfo.setMaxLines(2); operationInfo.setEllipsize(android.text.TextUtils.TruncateAt.END); updateOperationInfo();
        LinearLayout deck=row(root); LinearLayout.LayoutParams deckSize=new LinearLayout.LayoutParams(-1,0,1); deckSize.topMargin=dp(DECK_GAP); deck.setLayoutParams(deckSize); deck.setGravity(Gravity.TOP);
        appContent=new FrameLayout(this); deck.addView(appContent,new LinearLayout.LayoutParams(0,-1,1));
        sidebar=new LinearLayout(this); sidebar.setOrientation(LinearLayout.VERTICAL); sidebar.setPadding(0,0,0,0);
        if(landscape()){ LinearLayout.LayoutParams sideSize=new LinearLayout.LayoutParams(dp(sidebarWidth()),-1); sideSize.leftMargin=dp(DECK_GAP); deck.addView(sidebar,sideSize); } else root.addView(sidebar);
        appContent.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{ if(r-l>0&&b-t>0&&(r-l!=renderWidth||b-t!=renderHeight)){ renderWidth=r-l; renderHeight=b-t; renderCards(); } });
        LinearLayout memoryHeading=row(sidebar);memoryHeading.setTag("memoryHeading");memoryHeading.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(compactDock()?24:28)));TextView memoryTitle=text(memoryHeading,"Memory",16,false);memoryTitle.setTypeface(null,Typeface.BOLD);memoryTitle.setPadding(0,0,0,0);memoryTitle.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        systemRamPanel=new LinearLayout(this); systemRamPanel.setOrientation(LinearLayout.VERTICAL); systemRamPanel.setBackground(ramSurface()); systemRamPanel.setPadding(dp(10),dp(compactDock()?8:10),dp(10),dp(compactDock()?8:10)); systemRamPanel.setContentDescription("System RAM information"); sidebar.addView(systemRamPanel,new LinearLayout.LayoutParams(-1,-2));
        memory=text(systemRamPanel,"",11,false); memory.setPadding(0,0,0,0); systemRamChart=new LinearLayout(this); systemRamChart.setOrientation(LinearLayout.VERTICAL); systemRamPanel.addView(systemRamChart);
        memoryBars=new LinearLayout(this); memoryBars.setOrientation(LinearLayout.VERTICAL); memoryBars.setBackground(ramSurface()); memoryBars.setPadding(dp(10),dp(compactDock()?6:10),dp(10),dp(compactDock()?6:10)); LinearLayout.LayoutParams appRamSize=new LinearLayout.LayoutParams(-1,0,1); appRamSize.topMargin=dp(DECK_GAP); appRamSize.bottomMargin=dp(DECK_GAP); sidebar.addView(memoryBars,appRamSize);
        backgroundInfo=new TextView(this); backgroundInfo.setVisibility(View.GONE); sidebar.addView(backgroundInfo);
        Button allRam=button(landscape()?sidebar:header,"View RAM Details",()->{ ramPage=0; show(Page.MEMORY); });ramButton=allRam;tools.add(allRam);compactButton(allRam);allRam.setContentDescription("RAM details");allRam.setTooltipText("RAM details");Drawable ramGlyph=new ActionGlyph("ramchip",theme.text);ramGlyph.setBounds(0,0,dp(18),dp(18));allRam.setCompoundDrawables(ramGlyph,null,null,null);((LinearLayout.LayoutParams)allRam.getLayoutParams()).rightMargin=0;if(landscape())((LinearLayout.LayoutParams)allRam.getLayoutParams()).width=-1;
        if(!landscape()){ header.removeView(allRam); header.addView(allRam,3); tools.remove(allRam); tools.add(3,allRam); allRam.setText("RAM"); }
        sidebar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{ if(b-t!=ob-ot) updateBackground(); });
        for(Button tool:tools){ if(tool!=settings&&tool!=allRam) ((LinearLayout.LayoutParams)tool.getLayoutParams()).rightMargin=dp(compactToolbar()?4:DECK_GAP); } ((LinearLayout.LayoutParams)settings.getLayoutParams()).rightMargin=0;
        updateStatus(); updateMemory(); renderCards();
        createDock();
    }

    private int fitColumns(int count,int width,int height){int best=1;double score=Double.MAX_VALUE;for(int columns=1;columns<=Math.max(1,count);columns++){int rows=Math.max(1,(count+columns-1)/columns);double cellWidth=Math.max(1,(width-DECK_GAP*(columns-1))/(double)columns),cellHeight=Math.max(1,(height-DECK_GAP*(rows-1))/(double)rows);double candidate=Math.abs(Math.log(cellWidth/cellHeight/1.2))+(columns*rows-count)/(double)Math.max(1,count)*1.6;if(candidate<score){score=candidate;best=columns;}}return best;}
    private void renderCards(){
        if(appContent==null) return;
        String mode=viewMode(); boolean horizontal="cards".equals(mode),list="list".equals(mode),fit="fit".equals(mode);
        sidebar.setVisibility(landscape()?View.VISIBLE:View.GONE); compactMemory.setVisibility(sidebar.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
        if("fit".equals(viewMode())&&!cards.isEmpty()&&appContent.isLaidOut()&&android.animation.ValueAnimator.areAnimatorsEnabled()){ android.transition.AutoTransition transition=new android.transition.AutoTransition();transition.setDuration(240);android.transition.TransitionManager.beginDelayedTransition(appContent,transition); } appContent.removeAllViews(); cards.clear(); rail=null; appScroll=null; appGrid=null; splitRows=null;
        cardRow=new LinearLayout(this); cardRow.setGravity(Gravity.CENTER_VERTICAL);
        int available=appContent.getWidth()>0?Math.round(appContent.getWidth()/getResources().getDisplayMetrics().density):getResources().getConfiguration().screenWidthDp-40-(landscape()&&sidebar.getVisibility()==View.VISIBLE?sidebarWidth():0);
        int height=appContent.getHeight()>0?Math.round(appContent.getHeight()/getResources().getDisplayMetrics().density):Math.max(120,getResources().getConfiguration().screenHeightDp-130);
        boolean split=screenList.size()>1&&!tasks.isEmpty()&&splitScreens(); int headerSpace=split?(ScreenSections.sectionCount(tasks,screenOrder,mainDisplay)-1)*(1+DECK_GAP):0;
        if(horizontal&&split){ sections=new ScreenSections(tasks,screenOrder,mainDisplay,1,true,ScreenSections.Arrangement.ROWS); gridColumns=1; splitRows=splitCardRows(); cardRow=splitRows[0]; }
        else if(horizontal){ sections=new ScreenSections(tasks,screenOrder,mainDisplay,1,split); rail=new HorizontalScrollView(this); rail.setHorizontalScrollBarEnabled(false); appContent.addView(rail,new FrameLayout.LayoutParams(-1,-1)); rail.addView(cardRow,new HorizontalScrollView.LayoutParams(-2,-1)); gridColumns=1; }
        else {
            gridColumns=list?1:fit?fitColumns(tasks.size(),available,height-headerSpace):Math.max(2,available/128); sections=new ScreenSections(tasks,screenOrder,mainDisplay,gridColumns,split,list?ScreenSections.Arrangement.COLUMNS:ScreenSections.Arrangement.STACKED); gridColumns=sections.columns;
            appGrid=new GridLayout(this); appGrid.setColumnCount(gridColumns); appGrid.setAlignmentMode(GridLayout.ALIGN_BOUNDS);
            int minimum=Math.max(52,(int)Math.ceil(prefs().getInt("minLabelSp",12)*getResources().getDisplayMetrics().scaledDensity/getResources().getDisplayMetrics().density*1.4)+32);
            fitOverflow=fit&&(height-headerSpace-DECK_GAP*(Math.max(1,sections.cardRows)-1))/Math.max(1,sections.cardRows)<minimum;
            if(fit&&!fitOverflow) appContent.addView(appGrid,new FrameLayout.LayoutParams(-1,-1));
            else { appScroll=new ScrollView(this); appContent.addView(appScroll,new FrameLayout.LayoutParams(-1,-1)); appScroll.addView(appGrid,new ScrollView.LayoutParams(-1,-2)); }
        }
        if(tasks.isEmpty()){ if(!horizontal){ appContent.removeAllViews(); appContent.addView(cardRow,new FrameLayout.LayoutParams(-1,-1)); } text(cardRow,app.backend==null?"Settings → Connection to load apps":"Nothing to close",20,true); if(!dockZone){ toolZone=true; toolIndex=0; } markSelection(); return; }

        boolean screenColumns=sections.arrangement==ScreenSections.Arrangement.COLUMNS; int columnGap=screenColumns?DECK_GAP*2+1:DECK_GAP;
        int width=horizontal?dp(Math.max(116,Math.min(190,available/3-14))):dp(Math.max(1,(available-columnGap*(gridColumns-1))/gridColumns));
        int minLabel=prefs().getInt("minLabelSp",12),minimum=Math.max(52,(int)Math.ceil(minLabel*getResources().getDisplayMetrics().scaledDensity/getResources().getDisplayMetrics().density*1.4)+32);
        int cellHeight=horizontal?-1:dp(list?Math.max(88,minimum+18):fit?Math.max(minimum,(height-headerSpace-DECK_GAP*(Math.max(1,sections.cardRows)-1))/Math.max(1,sections.cardRows)):Math.max(104,Math.min(144,height/2-6)));
        boolean compact=getResources().getConfiguration().screenHeightDp<440;
        boolean tiny=fit&&cellHeight<dp(minimum+48),micro=fit&&cellHeight<dp(minimum+18);
        for(JSONObject task:tasks){
            if(sections.split) for(ScreenSections.Section section:sections.sections) if(section.dividerRow>=0&&section.start==cards.size()) sectionDivider(section,horizontal);
            LinearLayout card=new LinearLayout(this); card.setTransitionName("task:"+task.optInt("id")+":"+task.optString("package")); card.setOrientation(LinearLayout.VERTICAL); card.setGravity(list?Gravity.CENTER_VERTICAL:Gravity.CENTER); card.setPadding(dp(horizontal?12:8),dp(8),dp(horizontal?12:8),dp(8)); card.setFocusableInTouchMode(controllerMode); card.setDefaultFocusHighlightEnabled(false);
            if(horizontal){ int at=cards.size(); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width,-1); p.setMargins(0,0,(splitRows!=null?sections.right(at)>=0:at<tasks.size()-1)?dp(DECK_GAP):0,0); (splitRows!=null?splitRows[sections.slot(at)]:cardRow).addView(card,p); }
            else { int at=cards.size(); GridLayout.LayoutParams p=new GridLayout.LayoutParams(GridLayout.spec(sections.gridRow[at]),GridLayout.spec(sections.col[at])); p.width=width; p.height=cellHeight; p.setMargins(0,0,sections.col[at]<gridColumns-1?dp(columnGap):0,sections.cardRow[at]<sections.cardRows-1?dp(DECK_GAP):0); appGrid.addView(card,p); }
            LinearLayout stack=new LinearLayout(this); stack.setOrientation(LinearLayout.VERTICAL); stack.setGravity(Gravity.CENTER); card.addView(stack,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout statuses=new LinearLayout(this);statuses.setGravity(Gravity.CENTER);statuses.setTag("taskStatusRow");LinearLayout.LayoutParams statusSize=new LinearLayout.LayoutParams(-1,dp(tiny?0:18));statusSize.bottomMargin=dp(tiny?0:6);stack.addView(statuses,statusSize);statuses.setVisibility(tiny?View.GONE:View.VISIBLE);
            if(isCurrent(task.optString("package"))){ TextView current=text(statuses,"Current",9,false); current.setTag("currentBadge"); current.setTextColor(successColor()); GradientDrawable chip=rounded(theme.surface); chip.setStroke(dp(1),successColor()); current.setBackground(chip); current.setGravity(Gravity.CENTER); current.setPadding(dp(6),dp(1),dp(6),dp(1)); LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(18)); cp.gravity=Gravity.CENTER_HORIZONTAL; cp.bottomMargin=0; current.setLayoutParams(cp); current.setContentDescription("Current app: "+task.optString("label")+(locked(task)?", Protected":"")); }
            if(locked(task)){TextView lockBadge=text(statuses,tiny?"":"Protected",9,false);lockBadge.setTag("protectedBadge");Drawable lock=getDrawable(R.drawable.ic_lock).mutate();lock.setTint(theme.accent);lock.setBounds(0,0,dp(12),dp(12));lockBadge.setCompoundDrawables(lock,null,null,null);lockBadge.setCompoundDrawablePadding(dp(4));lockBadge.setGravity(Gravity.CENTER);lockBadge.setTextColor(theme.accent);GradientDrawable border=rounded(theme.surface);border.setStroke(dp(1),theme.accent);lockBadge.setBackground(border);lockBadge.setPadding(dp(6),dp(1),dp(6),dp(1));LinearLayout.LayoutParams badgeSize=new LinearLayout.LayoutParams(-2,dp(18));badgeSize.gravity=Gravity.CENTER_HORIZONTAL;badgeSize.leftMargin=dp(isCurrent(task.optString("package"))?6:0);lockBadge.setLayoutParams(badgeSize);}
            // Screen position is a symbol beside the name: always for apps on both screens, and unsplit for every app (split, the sections show it).
            // Chips stay for states (Not running, Other display). screenTag also feeds the card's spoken description.
            String screenTag=screenOrder.size()>1?ScreenSections.tag(task,screenOrder,!sections.split):null; LinearLayout tagRow=statuses;
            int where=screenOrder.size()>1?ScreenSections.position(task,screenOrder):0; boolean symbol=where==(ScreenGlyph.TOP|ScreenGlyph.BOTTOM)||where!=0&&!sections.split;
            if(screenTag!=null&&!symbol){TextView chip=text(statuses,screenTag,9,false);chip.setTag("screenTag");chip.setTextColor(theme.muted);GradientDrawable outline=rounded(theme.surface);outline.setStroke(dp(1),theme.muted);chip.setBackground(outline);chip.setGravity(Gravity.CENTER);chip.setPadding(dp(6),dp(1),dp(6),dp(1));chip.setSingleLine(true);chip.setEllipsize(android.text.TextUtils.TruncateAt.END);LinearLayout.LayoutParams chipSize=new LinearLayout.LayoutParams(-2,dp(18));chipSize.gravity=Gravity.CENTER_HORIZONTAL;chipSize.leftMargin=statuses.getChildCount()>1?dp(6):0;chip.setLayoutParams(chipSize);
                // A chip that doesn't fit beside Current/Protected (and the close tab) gets its own row instead of being squeezed.
                if(!tiny&&statuses.getChildCount()>1){ int used=0; for(int i=0;i<statuses.getChildCount();i++){ View c=statuses.getChildAt(i); c.measure(View.MeasureSpec.UNSPECIFIED,View.MeasureSpec.UNSPECIFIED); used+=c.getMeasuredWidth()+(i>0?dp(6):0); }
                    int room=width-dp(horizontal?24:16)-(prefs().getBoolean("cardClose",false)&&closable(task)?dp(CardCloseButton.width(false))*2:0);
                    if(used>room){ statuses.removeView(chip); chipSize.leftMargin=0; tagRow=new LinearLayout(this); tagRow.setGravity(Gravity.CENTER); tagRow.setTag("screenTagRow"); LinearLayout.LayoutParams rowSize=new LinearLayout.LayoutParams(-1,dp(18)); rowSize.bottomMargin=dp(6); stack.addView(tagRow,stack.indexOfChild(statuses)+1,rowSize); tagRow.addView(chip,chipSize); } }}
            LinearLayout body=new LinearLayout(this); body.setOrientation(list?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL); body.setGravity(Gravity.CENTER); stack.addView(body,new LinearLayout.LayoutParams(-1,-2));
            ImageView icon=new ImageView(this); icon.setImageDrawable(new IconArtwork(appIcon(task.optString("package")),prefs().getString("taskIconLook","original"),false,theme.accent)); icon.setContentDescription(task.optString("label")); int room=horizontal?(splitRows!=null?(height-DECK_GAP*2-1)/2:height):Math.round(cellHeight/getResources().getDisplayMetrics().density);int iconSize=list?36:Math.round(Math.max(24,Math.min(144,Math.min(Math.round(width/getResources().getDisplayMetrics().density)*.56f,Math.min(room*.48f,room-88))))); if(tiny) icon.setVisibility(View.GONE); body.addView(icon,new LinearLayout.LayoutParams(dp(iconSize),dp(iconSize)));
            LinearLayout labels=body; if(list){ labels=new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL); LinearLayout.LayoutParams labelSize=new LinearLayout.LayoutParams(0,-2,1); labelSize.leftMargin=dp(10); body.addView(labels,labelSize); }
            TextView name=text(labels,task.optString("label")+(task.optInt("windowCount",1)>1?" · "+task.optInt("windowCount")+" windows":""),Math.max(minLabel,micro?9:tiny?11:13),false); name.setGravity(list?Gravity.START:Gravity.CENTER); name.setMaxLines(1); name.setEllipsize(android.text.TextUtils.TruncateAt.END); name.setTypeface(null,Typeface.BOLD);
            if(symbol){ /* Greyscale for the Black and White and Glass icon styles (Glass adds its highlight); accent otherwise */ String look=prefs().getString("taskIconLook","original"); Drawable glyph=new IconArtwork(new ScreenGlyph(where,theme.accent,theme.muted,getResources().getDisplayMetrics().density),"mono".equals(look)||"glass".equals(look)?look:"original",false,theme.accent); glyph.setBounds(0,0,dp(14),dp(16)); name.setCompoundDrawables(null,null,glyph,null); name.setCompoundDrawablePadding(dp(6)); LinearLayout.LayoutParams fitName=new LinearLayout.LayoutParams(-2,-2); fitName.gravity=list?Gravity.START:Gravity.CENTER_HORIZONTAL; name.setLayoutParams(fitName); }
            long kb=task.optLong("pssKb",-1); String state=task.optString("memoryState","unavailable");
            String ram=kb>=0?MemoryUnits.pss(kb)+" MB RAM"+(state.equals("shared")?" · shared":""):state.equals("loading")?"RAM loading…":state.equals("not-reported")?"No process in snapshot":"RAM unavailable";
            TextView usage=text(labels,(tiny&&screenTag!=null&&!symbol?screenTag+" · ":"")+ram,horizontal?12:10,true); usage.setMaxLines(1); usage.setEllipsize(android.text.TextUtils.TruncateAt.END); if(micro) usage.setVisibility(View.GONE); usage.setGravity(list?Gravity.START:Gravity.CENTER);
            boolean locked=locked(task);
            TextView badge=text(labels,task.optBoolean("launcher")?(locked?"Launcher · protected":launcherIdle(task)?"Launcher · not running":"Launcher · unlocked"):locked?"Protected":failedPackage(task.optString("package"))?"Retry close":"Close",12,true); badge.setTextColor(locked?theme.muted:theme.accent); badge.setGravity(Gravity.CENTER);
            badge.setVisibility(View.GONE);badge.setTag("taskCloseHint");if(!locked){String closeBadge=ControllerBindings.badge(prefs(),"close");Drawable glyph=new ControllerBadge(closeBadge,theme.text);glyph.setBounds(0,0,dp(closeBadge.length()>1&&!ControllerBadge.symbol(closeBadge)?26:18),dp(18));badge.setCompoundDrawables(glyph,null,null,null);badge.setCompoundDrawablePadding(dp(4));badge.setContentDescription(closeBadge+": "+(failedPackage(task.optString("package"))?"Retry close":"Close app"));}
            if(!horizontal){ name.setPadding(0,0,0,0); usage.setPadding(0,0,0,0); badge.setPadding(0,0,0,0); badge.setVisibility(View.GONE); }

            // Fit all: the icon's 24dp minimum can push the RAM line out of a short card, so shrink the icon to the room left, or drop it below 16dp.
            if(fit&&!tiny){ int over=dp(8+8+18+6+8+2+3)+(tagRow!=statuses?dp(24):0)+icon.getLayoutParams().height+textHeight(name)+textHeight(usage)-cellHeight; if(over>0){ int fitted=icon.getLayoutParams().height-over; if(fitted<dp(16)) icon.setVisibility(View.GONE); else { icon.getLayoutParams().width=fitted; icon.getLayoutParams().height=fitted; } } }
            if(!tiny&&!list){name.setPadding(0,dp(8),0,dp(2));usage.setPadding(0,dp(3),0,0);stack.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{float roomAbove=Math.max(0,(card.getHeight()-stack.getHeight())/2f-card.getPaddingTop());stack.setTranslationY(-Math.min(dp(12),roomAbove));});}

            card.setContentDescription(task.optString("label")+(isCurrent(task.optString("package"))?", Current app":"")+(screenTag!=null?", "+screenTag:"")+(failedPackage(task.optString("package"))?", Close not confirmed; retry with "+ControllerBindings.badge(prefs(),"close"):""));
            boolean closeButton=prefs().getBoolean("cardClose",false)&&closable(task); if(closeButton){ card.setForeground(new CardCloseButton(theme.text,theme.raised,getResources().getDisplayMetrics().density,tiny)); int clear=dp(CardCloseButton.width(tiny)); statuses.setPadding(clear,0,clear,0); if(tagRow!=statuses) tagRow.setPadding(clear,0,clear,0); }
            card.setOnClickListener(v->{ dockZone=false; selection.select(task.optInt("id")); toolZone=false; markSelection(); if(closeButton&&CardCloseButton.hit(v.getWidth(),v.getHeight(),cardDownX,cardDownY,dp(44))) closeSelected(); else openSelected(); });
            card.setOnLongClickListener(v->{ dockZone=false; selection.select(task.optInt("id")); toolZone=false; markSelection(); protectSelected(); return true; });
            swipeToMove(card,task);
            cards.add(card);
        }
        if(screenColumns){ View line=new View(this); line.setBackgroundColor(theme.muted); line.setAlpha(.45f); line.setTag("sectionDivider"); line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); appContent.addView(line,new FrameLayout.LayoutParams(dp(1),-1,Gravity.CENTER_HORIZONTAL)); }
        if(appGrid!=null&&screenColumns) for(int slot=0;slot<2;slot++){ boolean present=false; for(ScreenSections.Section section:sections.sections) present|=section.slot==slot; if(!present){ android.widget.Space empty=new android.widget.Space(this); GridLayout.LayoutParams p=new GridLayout.LayoutParams(GridLayout.spec(0),GridLayout.spec(slot)); p.width=width; p.height=cellHeight; appGrid.addView(empty,p); } }
        markSelection();
    }
    /** Cards view on a split device: top-screen row above bottom-screen row, each scrolling on its own, with a thin line between. */
    /** Touch: drag a card toward the other screen's section to move it there (up/down when sections are stacked or in rows, left/right between the List columns). A vertical drag still scrolls a grid that scrolls. */
    // The listener only takes drags; a tap returns false and reaches the card's own click listener, so performClick still runs.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void swipeToMove(View card,JSONObject task){
        int target=sections!=null&&screenOrder.size()>1&&prefs().getBoolean("swipeMove",true)?ScreenSections.moveTarget(task,screenOrder):-1; if(target<0){ card.setOnTouchListener(this::recordCardDown); return; }
        // Unsplit, List still swipes sideways (it scrolls vertically); the other layouts swipe up/down as when split.
        ScreenSections.Arrangement arrangement=sections.split?sections.arrangement:"list".equals(viewMode())?ScreenSections.Arrangement.COLUMNS:ScreenSections.Arrangement.STACKED; boolean vertical=arrangement!=ScreenSections.Arrangement.COLUMNS,towardTop=target==screenOrder.get(0);
        int slop=android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        card.setOnTouchListener(new View.OnTouchListener(){
            // Axis per gesture. Fit all and Grid: while they scroll vertically, sideways only (left = top, as in List); otherwise either, by the first direction dragged. List stays sideways, Cards (rows scroll sideways) up/down.
            float startX,startY; boolean dragging,armed,upDown,either; ScreenSections.Arrangement axis=arrangement;
            float threshold(View v){ return Math.max(dp(40),(upDown?v.getHeight():v.getWidth())*.2f); }
            @Override public boolean onTouch(View v,MotionEvent e){
                int action=e.getActionMasked(); float dx=e.getRawX()-startX,dy=e.getRawY()-startY;
                if(action==MotionEvent.ACTION_DOWN){ recordCardDown(v,e); startX=e.getRawX(); startY=e.getRawY(); dragging=false; armed=false; boolean scrolls=vertical&&appScroll!=null&&(appScroll.canScrollVertically(1)||appScroll.canScrollVertically(-1)),cardRows="cards".equals(viewMode()); either=vertical&&!cardRows&&!scrolls; upDown=vertical&&(cardRows||!scrolls); axis=upDown?arrangement:ScreenSections.Arrangement.COLUMNS; return false; }
                if(action==MotionEvent.ACTION_MOVE){
                    if(!dragging&&either){ upDown=Math.abs(dy)>=Math.abs(dx); axis=upDown?arrangement:ScreenSections.Arrangement.COLUMNS; }
                    float along=upDown?dy:dx,across=upDown?dx:dy;
                    if(!dragging){
                        if(Math.abs(along)<slop||Math.abs(along)<Math.abs(across)) return false;
                        // Take the gesture: stop parents scrolling, and cancel the card's press and long-press.
                        dragging=true; v.getParent().requestDisallowInterceptTouchEvent(true); MotionEvent cancel=MotionEvent.obtain(e); cancel.setAction(MotionEvent.ACTION_CANCEL); v.onTouchEvent(cancel); cancel.recycle(); v.setTranslationZ(dp(8));
                    }
                    float toward=ScreenSections.swipeToward(axis,towardTop,dx,dy),shown=toward>0?along:along*.25f;
                    if(upDown) v.setTranslationY(shown); else v.setTranslationX(shown);
                    v.setAlpha(1-Math.min(.4f,Math.max(0,toward)/threshold(v)*.4f));
                    // A tick once releasing will move the app.
                    if(!armed&&toward>=threshold(v)){ armed=true; v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); } else if(armed&&toward<threshold(v)) armed=false;
                    return true;
                }
                if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                    if(!dragging) return false; dragging=false;
                    boolean move=action==MotionEvent.ACTION_UP&&ScreenSections.swipeToward(axis,towardTop,dx,dy)>=threshold(v);
                    v.animate().translationX(0).translationY(0).translationZ(0).alpha(1).setDuration(150).start();
                    if(move){ dockZone=false; toolZone=false; selection.select(task.optInt("id")); markSelection(); confirmMove(()->moveTask(task,target)); }
                    return true;
                }
                return false;
            }
        });
    }
    private static int textHeight(TextView t){ android.graphics.Paint.FontMetricsInt m=t.getPaint().getFontMetricsInt(); return m.bottom-m.top; }
    /** Where the last touch on a card started, so a tap in its corner close button closes instead of opening. */
    private float cardDownX=-1,cardDownY=-1;
    private boolean recordCardDown(View v,MotionEvent e){ if(e.getActionMasked()==MotionEvent.ACTION_DOWN){ cardDownX=e.getX(); cardDownY=e.getY(); } return false; }
    private LinearLayout[] splitCardRows(){
        LinearLayout stack=new LinearLayout(this); stack.setOrientation(LinearLayout.VERTICAL); appContent.addView(stack,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout[] result=new LinearLayout[2];
        for(int slot=0;slot<2;slot++){
            if(slot==1){ View line=new View(this); line.setBackgroundColor(theme.muted); line.setAlpha(.45f); line.setTag("sectionDivider"); line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1)); lp.setMargins(0,dp(DECK_GAP),0,dp(DECK_GAP)); stack.addView(line,lp); }
            HorizontalScrollView scroller=new HorizontalScrollView(this); scroller.setHorizontalScrollBarEnabled(false); LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); scroller.addView(row,new HorizontalScrollView.LayoutParams(-2,-1)); stack.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
            if(slot==0) rail=scroller; result[slot]=row;
        }
        return result;
    }
    /** Thin line between the top-screen and bottom-screen sections: a full-width grid row, or a vertical line in the horizontal Cards view. */
    /** One row of screen options in Settings → Behavior. Changing the top screen reorders the task sections. */
    private void screenChoice(String title,String key,String fallback,String[] keys,String[] labels){ screenChoice(formInfo,Page.SETTINGS,title,key,fallback,keys,labels); }
    private void screenChoice(LinearLayout parent,Page back,String title,String key,String fallback,String[] keys,String[] labels){
        smallNote(parent,title); LinearLayout choices=row(parent);
        for(int i=0;i<keys.length;i++){ String value=keys[i]; Button option=button(choices,labels[i],()->{ prefs().edit().putString(key,value).apply(); if(DisplayResolver.TOP_DISPLAY.equals(key)) rebuildTasks(); show(back); }); option.setSelected(value.equals(prefs().getString(key,fallback))); option.setCompoundDrawables(null,null,null,null); option.setTextSize(12); }
    }
    private void sectionDivider(ScreenSections.Section section,boolean horizontal){
        View line=new View(this); line.setBackgroundColor(theme.muted); line.setAlpha(.45f); line.setTag("sectionDivider"); line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(horizontal){ LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(1),-1); p.setMargins(0,dp(12),dp(DECK_GAP),dp(12)); cardRow.addView(line,p); return; }
        GridLayout.LayoutParams p=new GridLayout.LayoutParams(GridLayout.spec(section.dividerRow),GridLayout.spec(0,gridColumns)); p.height=dp(1); p.width=0; p.setGravity(Gravity.FILL_HORIZONTAL); p.bottomMargin=dp(DECK_GAP); appGrid.addView(line,p);
    }
    private void markSelection(){
        if(page!=Page.APPS) return;
        if(cards.isEmpty()&&!dockZone) toolZone=true;
        if(!tools.isEmpty()){ toolIndex=Math.max(0,Math.min(toolIndex,tools.size()-1)); for(int i=0;i<tools.size();i++) tools.get(i).setActivated(controllerMode&&toolZone&&i==toolIndex); if(controllerMode&&toolZone) tools.get(toolIndex).requestFocus(); }
        for(int i=0;i<cards.size();i++){
            boolean chosen=i==selection.index(); Drawable bg=new TaskCardSurface(theme,chosen&&!toolZone&&!dockZone,isCurrent(tasks.get(i).optString("package")),successColor(),getResources().getDisplayMetrics().density); cards.get(i).setBackground(bg); cards.get(i).setSelected(chosen);
        }
        updateStatus();
        if(dockZone&&dock!=null){ if(controllerMode) dock.focusItem(dockIndex); return; } else if(dock!=null) dock.blur();
        if(!toolZone && !cards.isEmpty()){
            View card=cards.get(selection.index()); if(controllerMode) card.requestFocus();
            main.post(()->{ if(page==Page.APPS && card.getParent()!=null && card.getParent().getParent() instanceof HorizontalScrollView){ HorizontalScrollView scroller=(HorizontalScrollView)card.getParent().getParent(); scroller.smoothScrollTo(Math.max(0,card.getLeft()-(scroller.getWidth()-card.getWidth())/2),0); } });
            if(appScroll!=null) main.post(()->{ if(page==Page.APPS&&card.isAttachedToWindow()) card.requestRectangleOnScreen(new android.graphics.Rect(0,0,card.getWidth(),card.getHeight()),false); });
        }
    }
    private boolean shortcutServiceEnabled(){
        android.view.accessibility.AccessibilityManager manager=getSystemService(android.view.accessibility.AccessibilityManager.class);
        if(!manager.isEnabled()) return false;
        for(android.accessibilityservice.AccessibilityServiceInfo info:manager.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
            if(info==null||info.getResolveInfo()==null||info.getResolveInfo().serviceInfo==null) continue;
            android.content.pm.ServiceInfo service=info.getResolveInfo().serviceInfo;
            if(getPackageName().equals(service.packageName) && HotkeyService.class.getName().equals(service.name)) return true;
        } return false;
    }
    private void closeVibration(LinearLayout parent){Page destination=page;toggle(parent,"Vibrate on close",prefs().getBoolean("vibrateClose",false),()->{prefs().edit().putBoolean("vibrateClose",!prefs().getBoolean("vibrateClose",false)).apply();show(destination);});Button option=(Button)parent.getChildAt(parent.getChildCount()-1);option.setPadding(dp(16),dp(6),dp(16),dp(6));}
    private CheckBox checkbox(LinearLayout parent,String label,boolean checked,android.widget.CompoundButton.OnCheckedChangeListener listener){
        CheckBox box=new CheckBox(this);box.setText(label);box.setTextSize(11);box.setTextColor(theme.text);box.setButtonTintList(android.content.res.ColorStateList.valueOf(theme.accent));box.setChecked(checked);box.setMinHeight(dp(44));box.setDefaultFocusHighlightEnabled(false);StateListDrawable focus=new StateListDrawable();GradientDrawable active=rounded(theme.selected);active.setStroke(dp(2),theme.accent);focus.addState(new int[]{android.R.attr.state_activated},active);focus.addState(new int[]{android.R.attr.state_focused},active);focus.addState(new int[]{},rounded(Color.TRANSPARENT));box.setBackground(focus);box.setFocusableInTouchMode(controllerMode);box.setOnCheckedChangeListener(listener);parent.addView(box,new LinearLayout.LayoutParams(-2,dp(44)));controls.add(box);return box;
    }
    private Button permissionRow(LinearLayout parent,String label,String reason,Runnable action){LinearLayout line=row(parent);Button option=button(line,label,action);option.setTextSize(12);option.setMaxLines(2);LinearLayout.LayoutParams actionSize=new LinearLayout.LayoutParams(0,dp(48),1);actionSize.rightMargin=dp(6);option.setLayoutParams(actionSize);TextView why=note(line,reason);why.setTextSize(11);why.setPadding(dp(4),0,0,0);why.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));return option;}
    private void setupPage(){
        setupStep=Math.max(0,Math.min(5,setupStep));if(setupStep!=2)inlineCapture=false;if(setupStep!=1)inlineConfirm=false;String[] names={"Permissions","Controller","Shortcuts","Appearance","Behavior","App protection"};
        if(setupStep==5){text(root,"Setup · 6 / 6 · Protect apps from closing",18,false);buildPicker(true);if(pickerApps==null)loadPickerApps();}
        else{
            formPage("Setup · "+(setupStep+1)+" / 6 · "+names[setupStep]);
            if(setupStep==0){
                permissionRow(formMain,app.backend==null?"Connect Shizuku":"✓ Shizuku connected","Required for Android tasks.",()->{if(app.backend==null)app.connect(true);});
                button(formMain,"Open Shizuku",()->{Intent intent=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");if(intent!=null)startActivity(intent);else openLink("https://shizuku.rikka.app/download/");});
                permissionRow(formMain,shortcutServiceEnabled()?"✓ Shortcut access enabled":"Allow shortcut access","Optional. Needed for hotkeys.",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
                permissionRow(formMain,notificationsAllowed()?"✓ Notifications allowed":"Allow notifications","Optional. RAM/shortcut alerts.",()->{if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)notificationPermission();else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));});
                note(formInfo,"Shizuku gives TaskDeck access to Android tasks using debugging privileges. Install and start it, then authorize TaskDeck. Pairing alone does not start it.");
                button(formInfo,"Official Shizuku guide",()->openLink("https://shizuku.rikka.app/guide/setup/"));LinearLayout downloads=row(formInfo);Button play=button(downloads,"Google Play",()->openLink("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"));Button github=button(downloads,"GitHub releases",()->openLink("https://github.com/RikkaApps/Shizuku/releases"));for(Button download:new Button[]{play,github}){download.setTextSize(12);LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(48),1);cell.rightMargin=download==play?dp(6):0;download.setLayoutParams(cell);}
                smallNote(formInfo,"Without root, restart Shizuku after reboot. On-screen task controls work without shortcut access.").setMaxLines(4);
            }else if(setupStep==1){
                LinearLayout labels=row(formMain);for(String style:new String[]{"abxy","playstation"}){Button choice=button(labels,style.equals("abxy")?"A/B/X/Y":"PlayStation",()->{ControllerBindings.selectProfile(prefs(),style);inlineConfirm=false;show(Page.SETUP);});choice.setSelected(style.equals(prefs().getBoolean("psLabels",false)?"playstation":"abxy"));setupThemes.add(choice);}
                button(formMain,inlineConfirm?"Press printed A / Cross…":"Calibrate confirm button",()->{inlineConfirm=true;app.setShortcutRecording(true);show(Page.SETUP);});
                note(formMain,prefs().getBoolean("confirmCalibrated",false)?"✓ Confirm calibrated":"Optional: keep the default mapping");note(formInfo,"Choose printed labels, then calibrate the printed A or Cross button. D-pad and left stick stay available. Individual actions can be remapped later in Settings.");
            }else if(setupStep==2){
                Button deck=button(formMain,inlineCapture&&!recordingQuickSwitch?"Recording deck shortcut…":"Record deck shortcut",()->startRecording(false));deck.setEnabled(shortcutServiceEnabled());
                smallNote(formMain,ShortcutKeys.decode(prefs().getString("shortcutChord","")).isEmpty()?"Not recorded":"✓ Deck shortcut calibrated");
                Button swap=button(formMain,inlineCapture&&recordingQuickSwitch?"Recording Quick Swap Apps…":"Record Quick Swap Apps",()->startRecording(true));swap.setEnabled(shortcutServiceEnabled());
                smallNote(formMain,ShortcutKeys.decode(prefs().getString("quickSwitchChord","")).isEmpty()?"Not recorded":"✓ Quick Swap Apps calibrated");
                recordLive=note(formInfo,inlineCapture?"Hold your combination, then release to save":"Hotkeys open TaskDeck or swap the last two apps.");recordSaved=note(formInfo,inlineCapture?"Recording…":"Deck: "+ShortcutKeys.labels(ShortcutKeys.decode(prefs().getString("shortcutChord","")))+"\nQuick Swap Apps: "+ShortcutKeys.labels(ShortcutKeys.decode(prefs().getString("quickSwitchChord",""))));
                note(formInfo,shortcutServiceEnabled()?"Hold up to four buttons and release. Saves automatically. Confirm, Back, Start, D-pad and L1/R1 remain available for setup navigation.":"Enable shortcut access on the Permissions page before recording. You can skip hotkeys.");
            }else if(setupStep==4){
                // The main Behavior options; the rest (and the dual-screen extras) stay in Settings → Behavior, as the Appearance step shows only the main look options.
                boolean dual=DisplayResolver.dualScreen(this);
                if(dual){screenChoice(formMain,Page.SETUP,"Top screen",DisplayResolver.TOP_DISPLAY,DisplayResolver.MAIN,new String[]{DisplayResolver.MAIN,DisplayResolver.SECONDARY},new String[]{"Main display","Secondary display"});screenChoice(formMain,Page.SETUP,"Open TaskDeck on",DisplayResolver.LAUNCH_SCREEN,DisplayResolver.BOTTOM,new String[]{DisplayResolver.TOP,DisplayResolver.BOTTOM,DisplayResolver.LAST},new String[]{"Top screen","Bottom screen","Last used"});}
                toggle(formMain,"Stay open after clearing",!prefs().getBoolean("exitAfterBulk",true),()->{prefs().edit().putBoolean("exitAfterBulk",!prefs().getBoolean("exitAfterBulk",true)).apply();show(Page.SETUP);});closeVibration(formMain);
                note(formInfo,dual?"Top screen says which display is on top. TaskDeck opens on the screen you pick; Last used opens where it was last shown.":"Choose what TaskDeck does after clearing apps.");
                smallNote(formInfo,dual?"More options, like swipe gestures, are in Settings → Behavior.":"More options are in Settings → Behavior.");
            }else{
                LinearLayout options=null;String[] values={"light","dark","oled","auto"};for(int i=0;i<values.length;i++){if(i%2==0)options=row(formMain);String value=values[i];Button option=button(options,value.equals("auto")?"Auto":value.equals("oled")?"OLED":value.equals("light")?"Light":"Dark",()->{prefs().edit().putString("theme",value).apply();show(Page.SETUP);});option.setSelected(value.equals(prefs().getString("theme","dark")));setupThemes.add(option);}
                accentColors(formInfo);
            }
        }
        LinearLayout nav=row(root);setupPrevious=button(nav,"Previous",()->{inlineCapture=false;inlineConfirm=false;setupStep--;controlIndex=-1;show(Page.SETUP);});setupPrevious.setEnabled(setupStep>0);Drawable l1=new ControllerBadge(setupStep==5?ControllerBindings.badge(prefs(),"exit"):"L1",theme.text);l1.setBounds(0,0,dp(setupStep==5?22:40),dp(setupStep==5?22:28));setupPrevious.setCompoundDrawables(l1,null,null,null);if(setupStep==5){View gap=new View(this);nav.addView(gap,new LinearLayout.LayoutParams(0,1,1));for(Button paging:new Button[]{pickerPrevious,pickerNext}){boolean previous=paging==pickerPrevious;Drawable badge=new ControllerBadge(previous?"L1":"R1",theme.text);badge.setBounds(0,0,dp(30),dp(20));paging.setText(previous?"Previous page":"Next page");paging.setAllCaps(false);paging.setTextSize(10);paging.setTextColor(theme.text);paging.setSingleLine(true);paging.setCompoundDrawablePadding(dp(6));StateListDrawable frame=new StateListDrawable();GradientDrawable selected=rounded(theme.selected);selected.setStroke(dp(2),theme.accent);frame.addState(new int[]{android.R.attr.state_activated},selected);frame.addState(new int[]{android.R.attr.state_focused},selected);frame.addState(new int[]{},ramSurface());paging.setBackground(frame);paging.setBackgroundTintList(null);paging.setDefaultFocusHighlightEnabled(false);paging.setStateListAnimator(null);paging.setCompoundDrawables(badge,null,null,null);paging.setPadding(dp(8),dp(4),dp(8),dp(4));paging.setMinWidth(0);paging.setMinimumWidth(0);paging.setMinHeight(dp(44));paging.setContentDescription(previous?"L1: Previous apps page":"R1: Next apps page");paging.setFocusableInTouchMode(controllerMode);nav.addView(paging,new LinearLayout.LayoutParams(-2,dp(44)));controls.add(paging);}View endGap=new View(this);nav.addView(endGap,new LinearLayout.LayoutParams(0,1,1));}else{View spacer=new View(this);nav.addView(spacer,new LinearLayout.LayoutParams(0,1,1));}
        setupNext=button(nav,setupStep==5?"Finish setup":"Next step",()->{inlineCapture=false;inlineConfirm=false;controlIndex=-1;if(setupStep<5){setupStep++;show(Page.SETUP);}else{prefs().edit().putBoolean("setupComplete",true).apply();show(Page.COMPLETE);}});Drawable r1=new ControllerBadge(setupStep==5?(prefs().getBoolean("psLabels",false)?"Options":"Start"):"R1",theme.text,setupStep==5);r1.setBounds(0,0,dp(setupStep==5?38:40),dp(setupStep==5?22:28));setupNext.setCompoundDrawables(r1,null,null,null);((LinearLayout.LayoutParams)setupNext.getLayoutParams()).rightMargin=0;setupNext.setEnabled(setupStep>0||app.backend!=null);for(Button navigation:new Button[]{setupPrevious,setupNext}){navigation.setPadding(dp(setupStep==5?10:16),dp(setupStep==5?4:6),dp(setupStep==5?10:16),dp(setupStep==5?4:6));navigation.setMinHeight(dp(setupStep==5?44:52));navigation.setMinimumHeight(dp(setupStep==5?44:52));if(setupStep==5){navigation.setTextSize(11);navigation.getLayoutParams().height=dp(44);}if(navigation.getBackground() instanceof InsetDrawable)navigation.setBackground(((InsetDrawable)navigation.getBackground()).getDrawable());}setupPrevious.setContentDescription((setupStep==5?ControllerBindings.badge(prefs(),"exit"):"L1")+": Previous");setupNext.setContentDescription((setupStep==5?(prefs().getBoolean("psLabels",false)?"Options":"Start"):"R1")+": "+setupNext.getText());
        if(setupStep==5&&getResources().getConfiguration().screenWidthDp<480){setupPrevious.setTooltipText("Previous setup step");setupNext.setTooltipText("Finish setup");setupPrevious.setText("");setupNext.setText("");}
        app.setShortcutRecording(inlineCapture||inlineConfirm);
    }
    private boolean shortcutConflict(Set<String> keys){ return ShortcutKeys.conflicts(keys,ShortcutKeys.decode(prefs().getString(recordingQuickSwitch?"shortcutChord":"quickSwitchChord",""))); }
    private void startRecording(boolean direct){if(!shortcutServiceEnabled()){showInline("Shortcut access is required. Choose Enable shortcut access.");return;}recordingQuickSwitch=direct;heldKeys.clear();capturedKeys.clear();captureDevice=null;if(page==Page.SETUP){inlineCapture=true;inlineConfirm=false;show(Page.SETUP);}else show(Page.CHORD);}
    private TextView smallNote(LinearLayout parent,String value){ TextView text=note(parent,value); text.setTextSize(12); text.setMaxLines(2); text.setEllipsize(android.text.TextUtils.TruncateAt.END); return text; }
    private void shortcutsPage(){
        formPage("Controller shortcuts"); text(formInfo,"Two independent actions",20,false);if(!shortcutServiceEnabled()){smallNote(formInfo,"Blocked: Android shortcut access is off.");button(formInfo,"Enable shortcut access",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));}
        button(formMain,"Record deck shortcut",()->startRecording(false)).setEnabled(shortcutServiceEnabled());
        button(formMain,"Record Quick Swap Apps",()->startRecording(true)).setEnabled(shortcutServiceEnabled());
        for(boolean direct:new boolean[]{false,true}){
            String enabled=direct?"quickSwitchEnabled":"shortcutEnabled",chord=direct?"quickSwitchChord":"shortcutChord";
            toggle(formMain,direct?"Quick Swap Apps":"Open-menu shortcut",prefs().getBoolean(enabled,false),()->{
                if(ShortcutKeys.decode(prefs().getString(chord,"")).isEmpty()){ startRecording(direct); return; }
                prefs().edit().putBoolean(enabled,!prefs().getBoolean(enabled,false)).apply(); show(Page.SHORTCUTS);
            });
        }
        button(formMain,"Shortcut service settings",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        smallNote(formInfo,"Deck: "+ShortcutKeys.labels(ShortcutKeys.decode(prefs().getString("shortcutChord",""))));
        smallNote(formInfo,"Quick Swap Apps: "+ShortcutKeys.labels(ShortcutKeys.decode(prefs().getString("quickSwitchChord",""))));
        smallNote(formInfo,"Service: "+(shortcutServiceEnabled()?"enabled":"access required"));
        smallNote(formInfo,"Quick Swap Apps switches the last two distinct apps without opening this menu. Nested/identical chords are rejected to prevent accidental triggers.");
    }
    private void detailNavigation(int count,Page target){
        LinearLayout nav=row(root); nav.setLayoutParams(new LinearLayout.LayoutParams(-1,-2)); Button previous=pagingButton(nav,"page_previous","Previous page",()->{ detailsPage--; show(target); }); pagePrevious=previous; previous.setEnabled(detailsPage>0); View gap=new View(this); nav.addView(gap,new LinearLayout.LayoutParams(0,1,1));
        pageNext=pagingButton(nav,"page_next","Next page",()->{ detailsPage++; show(target); }); pageNext.setEnabled((detailsPage+1)*2<count);
    }
    private void resultsPage(){
        formPage("Last action"); JSONObject report=app.lastOperation; JSONArray items=report==null?null:report.optJSONArray("items"); int count=items==null?0:items.length(); detailsPage=Math.max(0,Math.min(detailsPage,Math.max(0,(count-1)/2)));
        text(formInfo,"Per-app outcome",20,false); smallNote(formInfo,report==null?"No action recorded":report.optString("summary"));
        smallNote(formInfo,"Confirmed means Android no longer reports the task or the old launcher PID. Unverified results are not counted as successful closes.");
        if(count==0) note(formMain,"Nothing to report");
        for(int i=detailsPage*2;i<Math.min(count,detailsPage*2+2);i++){
            JSONObject item=items.optJSONObject(i); if(item==null) continue;
            TextView name=text(formMain,item.optString("label")+" · #"+item.optInt("id"),14,false); name.setMaxLines(1); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            smallNote(formMain,item.optString("action")+" · "+item.optString("status")); smallNote(formMain,item.optString("message"));
        }
        detailNavigation(count,Page.RESULTS);
    }
    private void windowsPage(){
        formPage("Choose window"); List<JSONObject> windows=windowGroup==null?Collections.emptyList():TaskGroups.expand(windowGroup); detailsPage=Math.max(0,Math.min(detailsPage,Math.max(0,(windows.size()-1)/2)));
        text(formInfo,windowGroup==null?"No app selected":windowGroup.optString("label"),20,false);
        smallNote(formInfo,windows.size()+" reported windows. Choose one to open it. Use the Group app windows toggle in Settings to close individual windows.");
        for(int i=detailsPage*2;i<Math.min(windows.size(),detailsPage*2+2);i++){
            JSONObject window=windows.get(i); Button option=button(formMain,window.optString("windowLabel","Window "+window.optInt("id")),()->openWindow(window)); option.setMaxLines(1); option.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        detailNavigation(windows.size(),Page.WINDOWS);
    }
    private void completionPage(){
        root.setGravity(Gravity.CENTER);
        SetupCheckView check=new SetupCheckView(this,theme.accent); root.addView(check,new LinearLayout.LayoutParams(dp(96),dp(96)));
        TextView done=text(root,"You're ready",22,false); done.setGravity(Gravity.CENTER); check.play();
        root.announceForAccessibility("Setup complete");
        main.postDelayed(()->{ if(page==Page.COMPLETE&&!isFinishing()&&!isDestroyed()) finishSetupAnimation(); },android.animation.ValueAnimator.areAnimatorsEnabled()?950:0);
    }
    /** Behavior: "Stay open after" with Opening, Moving, Swapping and Clearing side by side; a single-screen device keeps upstream's one toggle. */
    private void stayOpenToggles(){
        if(!DisplayResolver.dualScreen(this)){ toggle(formInfo,"Stay open after clearing",!prefs().getBoolean("exitAfterBulk",true),()->{prefs().edit().putBoolean("exitAfterBulk",!prefs().getBoolean("exitAfterBulk",true)).apply();show(Page.SETTINGS);}); return; }
        TextView label=smallNote(formInfo,"Stay open after"); ((LinearLayout.LayoutParams)label.getLayoutParams()).topMargin=dp(18); LinearLayout choices=row(formInfo); choices.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        stayToggle(choices,"Opening","stayAfterOpen",false,false); stayToggle(choices,"Moving","stayAfterMove",false,false); stayToggle(choices,"Swapping","stayAfterSwap",false,false); stayToggle(choices,"Clearing","exitAfterBulk",true,true);
    }
    /** One "Stay open after" toggle; exitAfterBulk is stored inverted (true = close), as upstream. */
    private void stayToggle(LinearLayout parent,String label,String key,boolean fallback,boolean inverted){
        boolean on=prefs().getBoolean(key,fallback)!=inverted;
        toggle(parent,label,on,()->{ prefs().edit().putBoolean(key,!prefs().getBoolean(key,fallback)).apply(); show(Page.SETTINGS); });
        Button option=(Button)parent.getChildAt(parent.getChildCount()-1); LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(48),1); if(parent.getChildCount()>1) size.leftMargin=dp(8); option.setLayoutParams(size);
        option.setTextSize(12); option.setPadding(dp(4),0,dp(4),0); option.setContentDescription("Stay open after "+label.toLowerCase(java.util.Locale.ROOT)+", "+(on?"on":"off"));
    }
    private void toggle(LinearLayout parent,String label,boolean enabled,Runnable action){
        Button option=button(parent,label+(enabled?" · On":" · Off"),action); option.setSelected(enabled); option.setContentDescription(label+", "+(enabled?"on":"off"));
        option.setCompoundDrawables(null,null,null,null);
        StateListDrawable states=new StateListDrawable();
        GradientDrawable onFocus=rounded(theme.accent); onFocus.setStroke(dp(3),theme.text);
        GradientDrawable offFocus=rounded(theme.raised); offFocus.setStroke(dp(3),theme.accent);
        GradientDrawable off=rounded(Color.TRANSPARENT); off.setStroke(dp(1),theme.muted);
        states.addState(new int[]{android.R.attr.state_selected,android.R.attr.state_activated},onFocus); states.addState(new int[]{android.R.attr.state_selected,android.R.attr.state_focused},onFocus);
        states.addState(new int[]{android.R.attr.state_selected},rounded(theme.accent)); states.addState(new int[]{android.R.attr.state_activated},offFocus); states.addState(new int[]{android.R.attr.state_focused},offFocus); states.addState(new int[]{},off);
        option.setBackground(new InsetDrawable(states,0,dp(6),0,dp(6))); int ink=Color.red(theme.accent)*.299+Color.green(theme.accent)*.587+Color.blue(theme.accent)*.114>150?Color.BLACK:Color.WHITE;
        option.setTextColor(enabled?ink:theme.text);if(label.equals("Swap sides")){Drawable swap=new ActionGlyph("switch",enabled?ink:theme.text);swap.setBounds(0,0,dp(18),dp(18));option.setCompoundDrawables(swap,null,null,null);}
        option.setLayoutParams(new LinearLayout.LayoutParams(label.equals("Swap sides")?-2:-1,dp(48)));
    }
    private void testFeedback(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){ prefs().edit().putBoolean("pendingRamFeedbackTest",true).apply(); notificationPermission(); }
        else { app.testMemoryFeedback(); if(page==Page.SETTINGS) show(Page.SETTINGS); }
    }
    private void settingsPage(){
        formPage("Settings"); String[] names={"Connection","Controller","Appearance","Behavior","Dock","Notifications","About"};
        settingsCategory=Math.max(0,Math.min(names.length-1,settingsCategory)); int categoryHeight=landscape()&&getResources().getConfiguration().screenHeightDp<440?40:44;
        if(landscape()){ ((LinearLayout.LayoutParams)formMain.getLayoutParams()).weight=.7f; ((LinearLayout.LayoutParams)((View)formInfo.getParent()).getLayoutParams()).weight=1.7f; }
        for(int i=0;i<names.length;i++){ final int category=i; Button item=button(formMain,names[i],()->{ settingsCategory=category; controlIndex=-1; show(Page.SETTINGS); if(controllerMode&&controls.size()>1+names.length) focusControl(1+names.length); }); item.setSelected(i==settingsCategory); if(i==0&&app.backend!=null){ Drawable check=new ActionGlyph("check",successColor()); check.setBounds(0,0,dp(18),dp(18)); item.setCompoundDrawables(item.getCompoundDrawables()[0],null,check,null); item.setContentDescription("Connection: connected"); } categories.add(item); item.setMinHeight(dp(categoryHeight)); item.setMinimumHeight(dp(categoryHeight)); item.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(categoryHeight))); }
        TextView sectionTitle=text(formInfo,names[settingsCategory],18,false); sectionTitle.setPadding(0,0,0,0); sectionTitle.setTypeface(null,Typeface.BOLD);sectionTitle.setIncludeFontPadding(false);sectionTitle.setLayoutParams(new LinearLayout.LayoutParams(-1,dp((int)Math.ceil(24*getResources().getConfiguration().fontScale))));
        if(settingsCategory==6&&landscape()&&getResources().getConfiguration().screenHeightDp<440)formInfo.setPadding(dp(12),dp(5),dp(12),dp(5));
        if(settingsCategory==0){
            TextView connection=smallNote(formInfo,app.backend==null?"Shizuku disconnected":"✓ Shizuku connected"); if(app.backend!=null) connection.setTextColor(successColor());
            button(formInfo,app.backend==null?"Connect Shizuku":"Connection settings",()->show(Page.CONNECT));
            button(formInfo,"Shizuku guide",()->openLink("https://shizuku.rikka.app/guide/setup/"));
            smallNote(formInfo,"Shizuku grants debugging access to Android tasks. Start it again after reboot.");
        } else if(settingsCategory==1){
            button(formInfo,"Button mapping",()->show(Page.MAPPING)); button(formInfo,"Configure shortcuts",()->show(Page.SHORTCUTS));
            smallNote(formInfo,"Service: "+(shortcutServiceEnabled()?"enabled":"access required"));
            smallNote(formInfo,"Choose letter or PlayStation labels, calibrate Confirm or remap individual deck actions.");
        } else if(settingsCategory==2){
            LinearLayout themes=row(formInfo);for(String value:new String[]{"light","dark","oled","auto"}){Button option=button(themes,value.equals("auto")?"Auto":value.equals("oled")?"OLED":value.equals("light")?"Light":"Dark",()->{prefs().edit().putString("theme",value).apply();show(Page.SETTINGS);});option.setSelected(value.equals(prefs().getString("theme","dark")));option.setCompoundDrawables(null,null,null,null);option.setTextSize(12);option.setPadding(dp(16),dp(4),dp(16),dp(4));option.setMinHeight(dp(40));option.setMinimumHeight(dp(40));option.getLayoutParams().height=dp(40);((LinearLayout.LayoutParams)option.getLayoutParams()).topMargin=0;((LinearLayout.LayoutParams)option.getLayoutParams()).bottomMargin=0;}
            accentColors(formInfo);iconLookControls(formInfo,false);
            toggle(formInfo,"Group apps",prefs().getBoolean("groupApps",true),()->{prefs().edit().putBoolean("groupApps",!prefs().getBoolean("groupApps",true)).apply();rebuildTasks();show(Page.SETTINGS);});smallNote(formInfo,"Group apps shows several windows of one app as a single card.");toggle(formInfo,"Close button on app cards",prefs().getBoolean("cardClose",false),()->{prefs().edit().putBoolean("cardClose",!prefs().getBoolean("cardClose",false)).apply();show(Page.SETTINGS);});smallNote(formInfo,"Allows for quick app closing using touch.");

        } else if(settingsCategory==3){
            if(DisplayResolver.externalConnected(this)){toggle(formInfo,"Use external display as second screen",prefs().getBoolean(DisplayResolver.EXTERNAL,false),()->{boolean external=!prefs().getBoolean(DisplayResolver.EXTERNAL,false);prefs().edit().putBoolean(DisplayResolver.EXTERNAL,external).apply();rebuildTasks();show(Page.SETTINGS);if(!external&&!DisplayResolver.screens(this).contains(DisplayResolver.current(this)))leaveExternalDisplay();});smallNote(formInfo,"Off: a connected monitor or TV is left alone. On: it counts as a second screen, for example a dual-screen add-on.");}
            if(DisplayResolver.dualScreen(this)){screenChoice("Top screen",DisplayResolver.TOP_DISPLAY,DisplayResolver.MAIN,new String[]{DisplayResolver.MAIN,DisplayResolver.SECONDARY},new String[]{"Main display","Secondary display"});screenChoice("Open TaskDeck on",DisplayResolver.LAUNCH_SCREEN,DisplayResolver.BOTTOM,new String[]{DisplayResolver.TOP,DisplayResolver.BOTTOM,DisplayResolver.LAST},new String[]{"Top screen","Bottom screen","Last used"});
                if(Build.VERSION.SDK_INT>=35)smallNote(formInfo,"If a dual-screen app covers TaskDeck, it will suspend the app to display properly.");}
            if(DisplayResolver.dualScreen(this)){toggle(formInfo,"Swipe apps to move screens",prefs().getBoolean("swipeMove",true),()->{prefs().edit().putBoolean("swipeMove",!prefs().getBoolean("swipeMove",true)).apply();show(Page.SETTINGS);});smallNote(formInfo,"Up/down in Cards, left/right in List (left is top). Fit all and Grid allow both.");}stayOpenToggles();closeVibration(formInfo);
        } else if(settingsCategory==4){
            button(formInfo,"Add apps to Dock",this::showPicker); button(formInfo,"Dock / Background",()->show(Page.DOCKSTYLE)); button(formInfo,"Icons",()->show(Page.DOCKLOOK)); button(formInfo,"Dock behavior",()->show(Page.DOCKBEHAVIOR));
            smallNote(formInfo,QuickAccess.read(prefs()).size()+" saved / "+QuickAccess.limit(prefs())+" max · use Add apps to Dock to remove or trim extras.");
        } else if(settingsCategory==5){
            toggle(formInfo,"RAM feedback",prefs().getBoolean("ramNotifications",true),()->{ boolean enabled=!prefs().getBoolean("ramNotifications",true); prefs().edit().putBoolean("ramNotifications",enabled).apply(); if(!enabled) getSystemService(NotificationManager.class).cancel(2); show(Page.SETTINGS); });
            toggle(formInfo,"Notification shortcut",shortcutVisible(),()->{ if(shortcutVisible()){ getSystemService(NotificationManager.class).cancel(1); prefs().edit().putBoolean("pendingNotificationShortcut",false).apply(); } else shortcutNotification(); show(Page.SETTINGS); });
            LinearLayout actions=row(formInfo); button(actions,"Test feedback",this::testFeedback); button(actions,"Permissions",()->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
            smallNote(formInfo,"Notifications "+(notificationsAllowed("ram_results")?"allowed":"blocked")+". Android controls banner visibility.");
        } else {
            TextView about=smallNote(formInfo,"TaskDeck "+versionName()+" · SilasDV · MIT\nVibecoded with OpenAI Codex.");about.setPadding(0,0,0,0);
            aboutLink(formInfo,"Ko-fi","ko-fi.com/silasdv","https://ko-fi.com/silasdv");aboutLink(formInfo,"GitHub","github.com/silasdv/TaskDeck","https://github.com/silasdv/TaskDeck"); LinearLayout utilities=new LinearLayout(this); utilities.setOrientation(LinearLayout.VERTICAL); formInfo.addView(utilities); compactButton(button(utilities,"Settings backup",()->show(Page.BACKUP))); compactButton(button(utilities,"Redo Setup",()->{prefs().edit().putBoolean("setupComplete",false).apply();setupStep=0;inlineCapture=false;inlineConfirm=false;show(Page.SETUP);}));
        }
    }
    private void aboutLink(LinearLayout parent,String label,String display,String url){LinearLayout line=row(parent);Button action=button(line,label,()->openLink(url));action.setPadding(dp(12),dp(4),dp(12),dp(4));TextView target=note(line,display);target.setTextSize(12);target.setPadding(dp(10),0,0,0);target.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
    private String profileName(){ String profile=ControllerBindings.profile(prefs()); return (profile.startsWith("playstation")?"PlayStation":"A/B/X/Y")+(profile.endsWith("_swapped")?" (swapped)":""); }
    private void mappingPage(){
        formPage("Button mapping");
        for(int i=0;i<ControllerBindings.ACTIONS.length;i++){
            String action=ControllerBindings.ACTIONS[i],name=ControllerBindings.NAMES[i]; if(ControllerBindings.DUAL_SCREEN.contains(action)&&!DisplayResolver.dualScreen(this)) continue;
            Button option=compactButton(button(formMain,name,()->{ bindingAction=action; show(Page.BIND); })); String printed=ControllerBindings.badge(prefs(),action);
            Drawable badge=new ControllerBadge(printed,theme.text); badge.setBounds(0,0,dp(printed.length()>1&&!ControllerBadge.symbol(printed)?30:22),dp(22)); option.setCompoundDrawables(badge,null,null,null); option.setContentDescription(name+": "+printed);
            option.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(40)));
            option.setBackground(new InsetDrawable(option.getBackground(),0,dp(3),0,dp(3)));
        }
        Button profile=button(formInfo,"Labels: "+profileName(),this::profileMenu); Drawable chevron=new ActionGlyph("next",theme.text); chevron.setBounds(0,0,dp(16),dp(16)); profile.setCompoundDrawables(null,null,chevron,null);
        button(formInfo,"Calibrate confirm button",()->show(Page.CONFIRM));
        button(formInfo,"Page navigation",()->show(Page.PAGING));
        button(formInfo,"Reset mapping",()->{ ControllerBindings.reset(prefs()); show(Page.MAPPING); });
        smallNote(formInfo,"Choose labels, calibrate Confirm or remap actions and page navigation. Setup keeps L1/R1.");
    }
    private void bindPage(){
        formPage("Assign controller button"); int index=java.util.Arrays.asList(ControllerBindings.ACTIONS).indexOf(bindingAction);
        text(formMain,ControllerBindings.paging(bindingAction)?(bindingAction.equals("page_previous")?"Previous page":"Next page"):ControllerBindings.NAMES[Math.max(0,index)],18,false); note(formMain,"Current: "+ControllerBindings.badge(prefs(),bindingAction));
        note(formInfo,"Press a controller button. Assigning an occupied button swaps its previous action. Start opens Settings and cannot be reassigned. D-pad, Android Back and the on-screen Back button remain available.");
    }
    private Button pagingButton(LinearLayout parent,String action,String label,Runnable callback){ Button b=button(parent,label,callback); if(action.equals("page_next")) ((LinearLayout.LayoutParams)b.getLayoutParams()).rightMargin=0; String hint=ControllerBindings.badge(prefs(),action); Drawable badge=new ControllerBadge(hint,theme.text); badge.setBounds(0,0,dp(hint.length()>1&&!ControllerBadge.symbol(hint)?28:20),dp(20)); b.setCompoundDrawables(badge,null,null,null); b.setContentDescription(label+": "+hint); return b; }
    private void pagingMappingPage(){ formPage("Page navigation"); pagingButton(formMain,"page_previous","Previous page",()->{ bindingAction="page_previous"; show(Page.BIND); }); pagingButton(formMain,"page_next","Next page",()->{ bindingAction="page_next"; show(Page.BIND); }); note(formInfo,"Applies to Dock app selection, RAM details and window pages. Main-screen actions are independent. Confirm and Back stay reserved."); }
    private void accentColors(LinearLayout parent){
        Page destination=page;
        colorColumns=8; TextView title=text(parent,"Accent Colors",12,false); title.setPadding(0,dp(2),0,dp(2));title.setLayoutParams(new LinearLayout.LayoutParams(-1,dp((int)Math.ceil(18*getResources().getConfiguration().fontScale))));
        AccentPalette palette=new AccentPalette(this); FrameLayout paletteArea=page==Page.SETTINGS?new BoundedPaletteFrame(this):new FrameLayout(this); parent.addView(paletteArea,new LinearLayout.LayoutParams(-1,landscape()?0:-2,landscape()?1:0)); paletteArea.addView(palette,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        for(int i=0;i<DeckTheme.ACCENT_KEYS.length;i++){ String key=DeckTheme.ACCENT_KEYS[i],name=DeckTheme.ACCENT_NAMES[i]; Button dot=button(parent,"",()->{ prefs().edit().putString("accentColor",key).apply(); show(destination); }); parent.removeView(dot); dot.setTag("accent:"+key); dot.setContentDescription(name+" accent"); dot.setTooltipText(name); dot.setPadding(0,0,0,0); dot.setMinHeight(0); dot.setMinimumHeight(0); dot.setCompoundDrawables(null,null,null,null); int color=key.equals("theme")?DeckTheme.resolve(prefs().getString("theme","dark"),getResources().getConfiguration().uiMode).accent:DeckTheme.accentColor(key); dot.setBackground(new AccentDot(color,theme.accent,theme.surface,theme.selected,getResources().getDisplayMetrics().density)); dot.setSelected(key.equals(prefs().getString("accentColor","theme"))); colorDots.add(dot); GridLayout.LayoutParams size=new GridLayout.LayoutParams(GridLayout.spec(i/8),GridLayout.spec(i%8)); size.width=dp(48); size.height=dp(48); palette.addView(dot,size); }
    }
    private void boundMenuButtons(LinearLayout pane){
        if(pane==null||!inside(pane,root)||dockConfig(page)||page==Page.APPS||page==Page.PICKER||page==Page.SETTINGS&&pane==formMain) return;
        Runnable fit=()->{ if(pane.getWidth()<=0) return; List<Button> group=new ArrayList<>(); int width=0,padding=dp(16); for(int i=0;i<pane.getChildCount();i++) if(pane.getChildAt(i) instanceof Button){ Button button=(Button)pane.getChildAt(i); width=Math.max(width,ReadableButtons.naturalWidth(button,padding)); group.add(button); } width=Math.min(width,Math.max(1,pane.getWidth()-pane.getPaddingLeft()-pane.getPaddingRight())); for(Button button:group){if(page==Page.DOCKSTYLE&&pane==formMain){button.getLayoutParams().width=width;button.requestLayout();}else ReadableButtons.fit(button,width,padding,page==Page.MAPPING?dp(40):dp(48));} if(page==Page.MAPPING&&pane==formMain&&pane.getHeight()>0){ int needed=0; for(Button button:group){ LinearLayout.LayoutParams size=(LinearLayout.LayoutParams)button.getLayoutParams(); needed+=size.height+size.topMargin+size.bottomMargin; } int vertical=Math.min(dp(7),Math.max(0,(pane.getHeight()-needed)/2)); if(pane.getPaddingTop()!=vertical) pane.setPadding(pane.getPaddingLeft(),vertical,pane.getPaddingRight(),vertical); } };

        pane.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{ if(r-l!=or-ol) fit.run(); }); pane.post(fit);
    }
    private void profileMenu(){String[] labels={"A/B/X/Y","A/B/X/Y (swapped)","PlayStation symbols","PlayStation symbols (swapped)"},values={"abxy","abxy_swapped","playstation","playstation_swapped"};choice("Button labels",labels,Arrays.asList(values).indexOf(ControllerBindings.profile(prefs())),index->{ControllerBindings.selectProfile(prefs(),values[index]);show(Page.MAPPING);});}
    private int successColor(){ return theme.currentColor(); }
    private String versionName(){ try { return getPackageManager().getPackageInfo(getPackageName(),0).versionName; } catch(Exception absent){ return "Unknown"; } }
    private void openLink(String url){ try { startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url))); } catch(ActivityNotFoundException unavailable){ feedback="No browser available"; updateStatus(); } }
    private void connectPage(){
        formPage("Shizuku connection"); status=text(formMain,app.status,15,false);
        button(formMain,"Open Shizuku",()->{ Intent intent=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api"); if(intent!=null) startActivity(intent); else { feedback="Install Shizuku from shizuku.rikka.app"; updateStatus(); } });
        button(formMain,app.backend==null?"Authorize / Connect":"Reconnect Shizuku",()->{ if(app.backend!=null) app.recoverBackend("Manual reconnect"); else app.connect(true); });
        button(formMain,prefs().getBoolean("setupComplete",false)?"Done":"Continue setup",()->{ show(prefs().getBoolean("setupComplete",false)?Page.SETTINGS:Page.SETUP); if(app.backend!=null) refresh(); });
        button(formInfo,"Official Shizuku guide",()->openLink("https://shizuku.rikka.app/guide/setup/")); note(formInfo,"Shizuku grants debugging-level access to Android tasks without root. "); note(formInfo,"1. Start Shizuku.\n2. Return and choose Authorize / Connect.\n3. Approve TaskDeck access.\n\nWithout root, restart Shizuku after reboot. TaskDeck uses it to access Android tasks.");
    }
    private void recordPage(){
        heldKeys.clear(); capturedKeys.clear(); captureDevice=null; formPage(page==Page.CHORD?(recordingQuickSwitch?"Record Quick Swap Apps":"Record deck shortcut"):"Calibrate confirm");
        recordLive=text(formMain,"Held now: none",16,false); recordSaved=text(formMain,"Recorded: none",16,false);
        recordLive.setMaxLines(2); recordSaved.setMaxLines(3); recordLive.setTextSize(14); recordSaved.setTextSize(14); recordLive.setEllipsize(android.text.TextUtils.TruncateAt.END); recordSaved.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text(formInfo,page==Page.CHORD?"Hold, release, save":prefs().getBoolean("psLabels",false)?"Press Cross":"Press printed A",20,false);
        note(formInfo,page==Page.CHORD?"Hold up to four buttons together, then release. Confirm or Start saves. D-pad, Confirm, Back and Start remain reserved for navigation.":"Press printed A or PlayStation Cross, matching your chosen labels. This calibrates the common face-button pair swap.");
        if(page==Page.CHORD){
            saveChord=button(formMain,"Save combination · Start",()->{ if(capturedKeys.isEmpty()||!heldKeys.isEmpty()||capturedKeys.size()>4) return; if(shortcutConflict(capturedKeys)){ recordSaved.setText("Conflicts with the other shortcut"); return; } prefs().edit().putString(recordingQuickSwitch?"quickSwitchChord":"shortcutChord",ShortcutKeys.encode(capturedKeys)).putBoolean(recordingQuickSwitch?"quickSwitchEnabled":"shortcutEnabled",true).apply(); show(prefs().getBoolean("setupComplete",false)?Page.SHORTCUTS:Page.SETUP); }); saveChord.setEnabled(false);
            button(formMain,"Record again",()->show(Page.CHORD));
            note(formInfo,"Choose an unused combination. Partial presses can reach your game. If both rear buttons report identical key and scan codes, assign different outputs in Retroid settings.");
        }
    }

    private void record(KeyEvent event){
        String key=ShortcutKeys.id(event);
        if(page==Page.CONFIRM||page==Page.SETUP&&inlineConfirm){
            if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0 && (event.getKeyCode()==96 || event.getKeyCode()==97)){
                ControllerBindings.calibrate(prefs(),event.getKeyCode()); inlineConfirm=false; feedback="Confirm button calibrated"; show(prefs().getBoolean("setupComplete",false)?Page.MAPPING:Page.SETUP);
            } return;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0){
            if(heldKeys.isEmpty()){captureDevice=event.getDeviceId();capturedKeys.clear();}
            if(!Objects.equals(captureDevice,event.getDeviceId())){ recordLive.setText("Use buttons from one controller"); return; }
            heldKeys.add(key);
            if(heldKeys.size()>=capturedKeys.size()){ capturedKeys.clear(); capturedKeys.addAll(heldKeys); }
        } else if(event.getAction()==KeyEvent.ACTION_UP && Objects.equals(captureDevice,event.getDeviceId())) heldKeys.remove(key);
        recordLive.setText("Held now: "+(heldKeys.isEmpty()?"none":ShortcutKeys.labels(heldKeys)));
        recordSaved.setText("Recorded: "+ShortcutKeys.labels(capturedKeys)+(shortcutConflict(capturedKeys)?" · conflicts with other shortcut":""));
        if(page==Page.SETUP){if(heldKeys.isEmpty()&&!capturedKeys.isEmpty()&&capturedKeys.size()<=4&&!shortcutConflict(capturedKeys)&&shortcutServiceEnabled()){prefs().edit().putString(recordingQuickSwitch?"quickSwitchChord":"shortcutChord",ShortcutKeys.encode(capturedKeys)).putBoolean(recordingQuickSwitch?"quickSwitchEnabled":"shortcutEnabled",true).apply();inlineCapture=false;show(Page.SETUP);}return;}
        saveChord.setEnabled(!capturedKeys.isEmpty() && heldKeys.isEmpty() && capturedKeys.size()<=4&&!shortcutConflict(capturedKeys));
        if(controllerMode && saveChord.isEnabled()) focusControl(controls.indexOf(saveChord));
    }
    private String recoveryMessage(String message){ String lower=message.toLowerCase(Locale.ROOT); if(lower.contains("deadobject")||lower.contains("timed out")||lower.contains("timeout")) return "Connection interrupted. Reconnect in Settings → Connection."; if(lower.contains("securityexception")) return "Android denied access. Check Shizuku access in Settings → Connection."; if(lower.contains("activitynotfoundexception")||lower.contains("namenotfoundexception")) return "App unavailable. Refresh the list or remove its shortcut."; return message; }
    private void updateStatus(){updateActionAvailability();
        if(status==null) return;
        if(!feedback.isEmpty()){ status.setText(recoveryMessage(feedback)); status.setVisibility(View.VISIBLE); }
        else if(page==Page.APPS){ status.setText(""); status.setVisibility(View.GONE); }
        else status.setText(app.status);
    }
    private long available(){ ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo(); getSystemService(ActivityManager.class).getMemoryInfo(info); return info.availMem; }
    private String sortCaption(){String sort=prefs().getString("sort","recent");return sort.equals("ram")?"RAM size":sort.equals("alphabetical")?"Alphabetical":"Recent";}
    /** Dual-screen devices group apps by screen unless "Split by screen" is turned off in the App view menu. */
    private boolean splitScreens(){ return prefs().getBoolean("splitScreens",true); }
    private String viewCaption(){String mode=viewMode();return mode.equals("cards")?"Cards":mode.equals("grid")?"Grid":mode.equals("list")?"List":"Fit all";}
    private void updateSortCaption(){for(Button tool:tools)if("sortDropdown".equals(tool.getTag())){tool.setText(sortCaption());tool.setContentDescription("Sort apps: "+sortCaption());}}
    private String viewMode(){ String mode=prefs().getString("view","fit"); return Set.of("fit","grid","list","cards").contains(mode)?mode:"fit"; }
    private void updateMemory(){
        if(memory==null) return;
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo(); getSystemService(ActivityManager.class).getMemoryInfo(info);
        if(compactMemory!=null) compactMemory.setText("Used "+MemoryUnits.bytes(info.totalMem-info.availMem)+" / "+MemoryUnits.bytes(info.totalMem)+" MB");
        String heading="System RAM\n",used=MemoryUnits.bytes(info.totalMem-info.availMem)+" MB";android.text.SpannableString label=new android.text.SpannableString(heading+used+" / "+MemoryUnits.bytes(info.totalMem)+" MB");label.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),heading.length(),heading.length()+used.length(),0);label.setSpan(new android.text.style.RelativeSizeSpan(1.4f),heading.length(),heading.length()+used.length(),0);memory.setText(label);memory.setLineSpacing(dp(5),1);updateBackground();
    }
    private int chartLabelHeight(){ float scale=getResources().getDisplayMetrics().scaledDensity/getResources().getDisplayMetrics().density; return Math.max(22,(int)Math.ceil(16*scale)+4); }
    private void chart(LinearLayout parent,String label,long value,long maximum){ chart(parent,label,value,maximum,true); }
    private void chart(LinearLayout parent,String label,long value,long maximum,boolean showLabel){
        TextView name=text(parent,label,12,true); name.setPadding(0,dp(1),0,dp(1)); name.setSingleLine(true); name.setEllipsize(android.text.TextUtils.TruncateAt.END); name.setIncludeFontPadding(false); name.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(chartLabelHeight()))); name.setContentDescription(label); name.setVisibility(showLabel?View.VISIBLE:View.GONE);
        ProgressBar bar=new RamBar(this,theme.accent,theme.raised); bar.setMax(1000); bar.setProgress(maximum>0?(int)Math.min(1000,Math.max(0,value)*1000d/maximum):0); bar.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent)); bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(theme.raised)); bar.setContentDescription(label); bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,dp(5)); size.bottomMargin=dp(3); parent.addView(bar,size);
    }
    private List<JSONObject> ramEntries(){
        Map<String,JSONObject> entries=new LinkedHashMap<>(); for(JSONObject task:rawTasks) entries.put(task.optString("package"),task);
        for(JSONObject task:backgroundApps) entries.put(task.optString("package",task.optString("label")),task);
        List<JSONObject> result=new ArrayList<>(entries.values()); result.sort((a,b)->Long.compare(b.optLong("pssKb",-1),a.optLong("pssKb",-1))); return result;
    }
    private void updateBackground(){
        if(backgroundInfo==null||memoryBars==null) return;
        List<JSONObject> entries=ramEntries(); memoryBars.removeAllViews(); ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo(); getSystemService(ActivityManager.class).getMemoryInfo(info);
        if(systemRamChart!=null){ systemRamChart.removeAllViews(); chart(systemRamChart,"Used RAM",info.totalMem-info.availMem,info.totalMem,false); }
        LinearLayout sampleHeading=row(memoryBars);sampleHeading.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(compactDock()?18:22)));TextView title=text(sampleHeading,"App RAM",12,false);title.setPadding(0,0,0,0);title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        ramAgeLabel=text(sampleHeading,sampleAge(),9,true);ramAgeLabel.setPadding(dp(4),0,0,0);ramAgeLabel.setSingleLine(true);ramAgeLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);ramAgeLabel.setGravity(Gravity.END);ramAgeLabel.setLayoutParams(new LinearLayout.LayoutParams(dp(96),-2));
        int height=memoryBars.getHeight()>0?Math.round(memoryBars.getHeight()/getResources().getDisplayMetrics().density):100;
        height-=Math.round((memoryBars.getPaddingTop()+memoryBars.getPaddingBottom())/getResources().getDisplayMetrics().density); int limit=Math.max(0,(height-(compactDock()?20:24))/(chartLabelHeight()+8)); long max=info.totalMem/1024;
        for(int i=0;i<Math.min(entries.size(),limit);i++){
            JSONObject task=entries.get(i);long kb=task.optLong("pssKb",-1);LinearLayout line=row(memoryBars);line.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(chartLabelHeight()+8)));

            TextView name=text(line,task.optString("label"),11,false);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setPadding(0,0,dp(5),0);name.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            ProgressBar bar=new RamBar(this,theme.accent,theme.raised);bar.setMax(1000);bar.setProgress(max>0?(int)Math.min(1000,Math.max(0,kb)*1000d/max):0);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(theme.raised));bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);line.addView(bar,new LinearLayout.LayoutParams(dp(40),dp(6)));
            TextView value=text(line,kb>=0?MemoryUnits.pss(kb)+" MB":"—",10,true);value.setSingleLine(true);value.setGravity(Gravity.END);value.setPadding(dp(4),0,0,0);value.setLayoutParams(new LinearLayout.LayoutParams(dp(57),-2));line.setContentDescription(task.optString("label")+", "+(kb>=0?MemoryUnits.pss(kb)+" MB RAM":"RAM unavailable"));
        }
        if(entries.isEmpty()&&height>48) smallNote(memoryBars,"No app sample yet");
        StringBuilder value=new StringBuilder("System & cache also use RAM.\nCan't close here");
        for(JSONObject item:backgroundApps) value.append("\n").append(item.optString("label")).append(item.optLong("pssKb",-1)>=0?" · ~"+MemoryUnits.pss(item.optLong("pssKb"))+" MB":" · n/a");
        backgroundInfo.setText(value.toString());
    }
    private void memoryPage(){
        formPage("RAM usage");button(formMain,"Refresh RAM",this::refreshRam);ramAgeLabel=smallNote(formMain,sampleAge()); ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo(); getSystemService(ActivityManager.class).getMemoryInfo(info);
        text(formMain,"System RAM",18,false); chart(formMain,"Used "+MemoryUnits.bytes(info.totalMem-info.availMem)+" MB",info.totalMem-info.availMem,info.totalMem);
        smallNote(formMain,"Total "+MemoryUnits.bytes(info.totalMem)+" MB");
        smallNote(formMain,"RAM includes Android, services and cache.");
        smallNote(formMain,"All bars scale to total RAM. App PSS estimates do not add up to system usage.");
        smallNote(formMain,"1 MB = 1,000,000 bytes. Background-only apps cannot be closed here.");
        List<JSONObject> entries=ramEntries(); int size=Math.max(1,(getResources().getConfiguration().screenHeightDp-190)/(chartLabelHeight()+8)),pages=Math.max(1,(entries.size()+size-1)/size); ramPage=Math.max(0,Math.min(ramPage,pages-1));
        text(formInfo,"App RAM · "+(ramPage+1)+" / "+pages,18,false); long max=info.totalMem/1024;
        for(int i=ramPage*size;i<Math.min(entries.size(),(ramPage+1)*size);i++){ JSONObject task=entries.get(i); long kb=task.optLong("pssKb",-1); chart(formInfo,task.optString("label")+" · "+(kb>=0?MemoryUnits.pss(kb)+" MB":"unavailable"),kb,max); }
        if(entries.isEmpty()) smallNote(formInfo,"No app sample available");
        LinearLayout nav=row(root); pagePrevious=pagingButton(nav,"page_previous","Previous page",()->{ ramPage--; show(Page.MEMORY); }); pagePrevious.setEnabled(ramPage>0); View spacer=new View(this); nav.addView(spacer,new LinearLayout.LayoutParams(0,1,1)); pageNext=pagingButton(nav,"page_next","Next page",()->{ ramPage++; show(Page.MEMORY); }); pageNext.setEnabled(ramPage+1<pages);
    }
    private void rebuildTasks(){
        List<JSONObject> visible=TaskOrder.arrange(rawTasks,"recent",this::locked);
        tasks.clear(); tasks.addAll(TaskOrder.arrange(TaskGroups.group(visible,prefs().getBoolean("groupApps",true)),prefs().getString("sort","recent"),this::locked));
        screenList=DisplayResolver.screens(this); screenOrder=DisplayResolver.order(screenList,prefs().getString(DisplayResolver.TOP_DISPLAY,DisplayResolver.MAIN)); screenCurrent=screenOrder.size()>1?ScreenSections.currentPackages(rawTasks,screenOrder,suspendedTask()):Collections.emptySet(); mainDisplay=screenList.isEmpty()?0:screenList.get(0);
        if(screenList.size()>1&&splitScreens()){ List<JSONObject> bySection=ScreenSections.arrange(tasks,screenOrder,mainDisplay); tasks.clear(); tasks.addAll(bySection); }
        else if(screenList.size()>1&&prefs().getBoolean("sortByScreen",false)){ List<JSONObject> grouped=ScreenSections.byScreen(tasks,screenOrder); tasks.clear(); tasks.addAll(grouped); }
        List<Integer> ids=new ArrayList<>(); for(JSONObject task:tasks) ids.add(task.optInt("id")); selection.update(ids);
        if(resetSelection){ selection.first(); toolZone=tasks.isEmpty(); toolIndex=0; resetSelection=false; }
        if(page==Page.APPS){ renderCards(); renderDock(); } updateStatus(); updateOperationInfo();
    }
    private void refresh(){
        updateMemory(); ITaskBackend backend=app.backend; if(backend==null) return; if(busy){ pendingRefresh=true; return; }
        busy=true;refreshingTasks=true;memoryRequestSerial++;samplingMemory=false; int generation=++catalogGeneration; memoryStatus="Loading task list"; updateStatus();
        app.request("Task list",8000,()->{ configureBackend(backend); return new JSONObject(backend.readTasks()); },result->{
            if(generation!=catalogGeneration||isDestroyed()) return; busy=false;refreshingTasks=false;
            if(result.has("error")){ readError=true; pendingRefresh=false;pendingBulk=0; feedback=result.optString("error"); updateStatus(); return; }
            if(app.backend!=backend) return;
            if(readError){ feedback=""; readError=false; } app.backendHealthy();
            app.status="Connected · backend "+result.optInt("backendVersion",10)+" · UID "+result.optInt("uid")+" · Android API "+result.optInt("sdk");
            if(!result.optString("protectionWarning").isEmpty()) feedback=result.optString("protectionWarning")+" · protection cannot be checked";
            rawTasks.clear(); backgroundApps.clear(); JSONArray rows=result.optJSONArray("tasks");
            if(rows!=null) for(int i=0;i<rows.length();i++){ JSONObject task=rows.optJSONObject(i); if(task!=null){ try { task.put("recentRank",i); } catch(JSONException ignored){} rawTasks.add(task); } } rememberScreens(); tasksFresh=true;
            if(captureEntry){ entryTask=result.optJSONObject("previousTask"); captureEntry=false; }
            rebuildTasks(); memoryStatus="RAM loading; tasks ready";if(pendingBulk!=0&&page==Page.APPS){int action=pendingBulk;pendingBulk=0;pendingRefresh=false;if(action==1)closeAll();else closeOthers();return;}
            requestRamSample();
            if(pendingRefresh){ pendingRefresh=false; refresh(); }
        });
    }

    private void refreshRam(){if(app.backend==null){showInline("Shizuku disconnected. Open Connection settings.");return;}requestRamSample();}
    private void requestRamSample(){ITaskBackend backend=app.backend;if(backend==null)return;int serial=++memoryRequestSerial,generation=catalogGeneration;samplingMemory=true;updateMemory();app.requestMemory("RAM sample",5000,()->new JSONObject(backend.readMemory()),sample->{if(serial!=memoryRequestSerial||generation!=catalogGeneration||isDestroyed()||isFinishing()||app.backend!=backend)return;samplingMemory=false;
                if(sample.has("error")){
                    memorySampleError=sample.optString("error");memoryStatus=memorySampleError;
                    for(JSONObject task:rawTasks) try { task.put("pssKb",-1).put("memoryState","unavailable"); } catch(JSONException ignored){}
                } else {
                    memorySampleAt=SystemClock.elapsedRealtime();memorySampleError="";memoryStatus="RAM snapshot ready"; Map<String,JSONObject> byPackage=new HashMap<>(); JSONArray values=sample.optJSONArray("samples");
                    if(values!=null) for(int i=0;i<values.length();i++){ JSONObject value=values.optJSONObject(i); if(value!=null) byPackage.put(value.optString("package"),value); }
                    for(JSONObject task:rawTasks){ JSONObject value=byPackage.get(task.optString("package")); try { task.put("pssKb",value==null?-1:value.optLong("pssKb",-1)).put("memoryState",value==null?"unavailable":value.optString("memoryState","unavailable")); } catch(JSONException ignored){} }
                    backgroundApps.clear(); JSONArray background=sample.optJSONArray("backgroundApps"); if(background!=null) for(int i=0;i<background.length();i++) if(background.optJSONObject(i)!=null) backgroundApps.add(background.optJSONObject(i)); updateBackground();
                } rebuildTasks(); if(page==Page.MEMORY) show(Page.MEMORY);
        });}
    private String sampleAge(){if(samplingMemory)return "App sample: loading…";if(!memorySampleError.isEmpty())return "App sample unavailable";if(memorySampleAt<0)return "App sample: not sampled";long age=Math.max(0,(SystemClock.elapsedRealtime()-memorySampleAt)/1000);return "App sample: "+age+"s ago"+(age>=30?" · stale":"");}
    private JSONObject selected(){ Integer id=selection.id(); if(id!=null) for(JSONObject task:tasks) if(task.optInt("id")==id) return task; return null; }
    private void openSelected(){
        if(dockZone&&dock!=null){ dock.openSelected(); return; }
        JSONObject task=selected(); ITaskBackend backend=app.backend;if(backend==null){showInline("Shizuku disconnected · Refresh to reconnect");return;} if(task==null || busy) return;
        if(task.optBoolean("launcher")){
            Intent launch=task.optBoolean("home")?new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME):getPackageManager().getLaunchIntentForPackage(task.optString("package"));
            if(launch==null) launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(task.optString("package"));
            try { startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); } catch(RuntimeException failure){ feedback="Cannot open launcher: "+failure.getClass().getSimpleName(); updateStatus(); } return;
        }
        openWindow(task);
    }
    private JSONObject taskScreens(){ try { return new JSONObject(prefs().getString(DisplayResolver.TASK_SCREENS,"{}")); } catch(JSONException broken){ return new JSONObject(); } }
    /** Remembers each recent task's screen while it runs, so it reopens and is listed there after Android stops it. */
    private void rememberScreens(){
        List<Integer> screens=DisplayResolver.screens(this); if(screens.size()<2) return;
        JSONObject remembered=DisplayResolver.rememberTasks(taskScreens(),rawTasks,screens); String next=remembered.toString();
        if(!next.equals(prefs().getString(DisplayResolver.TASK_SCREENS,"{}"))) prefs().edit().putString(DisplayResolver.TASK_SCREENS,next).apply();
        // Stopped apps are listed under the screen they were last on.
        for(JSONObject task:rawTasks){ int screen=DisplayResolver.reopen(remembered,task,screens); if(screen!=DisplayResolver.NONE) try { task.put("lastDisplayId",screen); } catch(JSONException ignored){} }
    }
    private int reopenScreen(JSONObject task){ return DisplayResolver.reopen(taskScreens(),task,DisplayResolver.screens(this)); }
    private static String openRecent(ITaskBackend backend,JSONObject task,int screen) throws RemoteException {
        return screen==DisplayResolver.NONE?backend.openTask(task.optInt("id"),task.optString("package")):backend.openTaskOn(task.optInt("id"),task.optString("package"),screen);
    }
    private void openWindow(JSONObject task){
        ITaskBackend backend=app.backend; if(backend==null||busy) return; busy=true; int screen=reopenScreen(task);
        app.request("Open app",5000,()->new JSONObject(openRecent(backend,task,screen)),result->{
            busy=false; if(isDestroyed()) return; if(!result.has("error")) opened(screen!=DisplayResolver.NONE?screen:task.optInt("displayId",DisplayResolver.NONE)); else if(result.optBoolean("notStarted")) launchFresh(task.optString("package"),screen); else { feedback=result.optString("error"); updateStatus(); }
        });
    }
    /** Android would not restore the stopped task (it restarts as the app that last launched it, which is in the background), so start the app from TaskDeck, which is in front. */
    private void launchFresh(String pkg,int screen){
        Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);
        if(intent==null){ feedback="Android could not reopen "+launchLabel(pkg); updateStatus(); return; }
        try { intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); if(screen==DisplayResolver.NONE) startActivity(intent); else startActivity(intent,DisplayResolver.on(screen)); opened(screen); }
        catch(RuntimeException denied){ feedback="Android could not reopen "+launchLabel(pkg); updateStatus(); }
    }
    private Set<String> protectedApps(){ return new HashSet<>(prefs().getStringSet("protectedApps",Collections.emptySet())); }
    private String[] protectedArray(){ return protectedApps().toArray(new String[0]); }
    private Set<String> unlockedLaunchers(){ return new HashSet<>(prefs().getStringSet("unlockedLaunchers",Collections.emptySet())); }
    private void configureBackend(ITaskBackend backend) throws android.os.RemoteException { backend.setProtectedPackages(protectedArray()); backend.setUnlockedLaunchers(unlockedLaunchers().toArray(new String[0])); }
    private boolean locked(JSONObject task){ return TaskOrder.mandatory(task)||protectedApps().contains(task.optString("package")) ; }
    private boolean launcherIdle(JSONObject task){ return task.optBoolean("launcher")&&task.optBoolean("synthetic")&&"not-reported".equals(task.optString("memoryState")); }
    private boolean closable(JSONObject task){ return !locked(task)&&!launcherIdle(task); }
    private void closeSelected(){ if(dockZone){ feedback="Select an open app card to close it"; updateStatus(); return; } JSONObject task=selected(); if(task==null) return; if(!closable(task)){ feedback=locked(task)?"This app is protected":"Launcher is not running · Select to restart"; updateStatus(); return; } remove(TaskGroups.expand(task),0); }
    private void closeAll(){
        if(busy){if(refreshingTasks)pendingBulk=1;return;}
        List<JSONObject> eligible=new ArrayList<>(); for(JSONObject task:tasks) if(closable(task)) eligible.addAll(TaskGroups.expand(task));
        remove(eligible,prefs().getBoolean("exitAfterBulk",true)?1:0);
    }
    private void closeOthers(){
        if(busy){if(refreshingTasks)pendingBulk=2;return;}
        // With two screens, keep the current app on each screen.
        boolean dual=screenOrder.size()>1; Set<String> keep=dual?screenCurrent:entryTask==null?Collections.emptySet():Collections.singleton(entryTask.optString("package"));
        if((dual?keep.isEmpty():entryTask==null) && !tasks.isEmpty()){ feedback="Previous app could not be identified. Reopen TaskDeck from that app."; updateStatus(); return; }
        List<JSONObject> eligible=new ArrayList<>();
        for(JSONObject task:tasks) if(closable(task)&&!keep.contains(task.optString("package"))) eligible.addAll(TaskGroups.expand(task));
        remove(eligible,prefs().getBoolean("exitAfterBulk",true)?2:0);
    }
    private void viewMenu(){
        List<Button> options=new ArrayList<>(); int[] cursor={0},axis={0};
        LinearLayout panel=new LinearLayout(this){
            private void move(int delta){ cursor[0]=Math.max(0,Math.min(options.size()-1,cursor[0]+delta)); for(int i=0;i<options.size();i++) options.get(i).setActivated(i==cursor[0]); options.get(cursor[0]).requestFocus(); }
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                setInputMode(true); int key=event.getKeyCode(),confirm=ControllerBindings.code(prefs(),"open"),back=ControllerBindings.code(prefs(),"exit");
                if(key==back||key==KeyEvent.KEYCODE_BACK){ if(event.getAction()==0) protectionPopup.dismiss(); return true; }
                if(key>=19&&key<=22){ if(event.getAction()==0) move(key==19||key==21?-1:1); return true; }
                if(key==confirm||key==23){ if(event.getAction()==0&&event.getRepeatCount()==0) options.get(cursor[0]).performClick(); return true; }
                return super.dispatchKeyEvent(event);
            }
            @Override public boolean onGenericMotionEvent(MotionEvent event){
                if(!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.onGenericMotionEvent(event);
                setInputMode(true); float x=event.getAxisValue(MotionEvent.AXIS_HAT_X),y=event.getAxisValue(MotionEvent.AXIS_HAT_Y);
                if(Math.abs(x)<.55f) x=event.getAxisValue(MotionEvent.AXIS_X); if(Math.abs(y)<.55f) y=event.getAxisValue(MotionEvent.AXIS_Y);
                float value=Math.abs(x)>Math.abs(y)?x:y; int next=value>.55f?1:value<-.55f?-1:0;
                if(next!=0&&next!=axis[0]) move(next); axis[0]=next; return true;
            }
            @Override public boolean dispatchTouchEvent(MotionEvent event){ if(event.getActionMasked()==0) setInputMode(false); return super.dispatchTouchEvent(event); }
        };
        panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(20),dp(16),dp(20),dp(16)); panel.setBackground(rounded(theme.surface));
        int previous=controls.size(); Button first=null;
        // Title on the left; on dual-screen devices "Split by screen" sits right-aligned on the same line, first in controller order (Up from Cards).
        LinearLayout heading=new LinearLayout(this); heading.setGravity(Gravity.CENTER_VERTICAL); panel.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        TextView title=text(heading,"App view",21,false); title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        if(screenList.size()>1){ boolean on=splitScreens(); Button split=button(heading,"Split by screen · "+(on?"On":"Off"),()->{ prefs().edit().putBoolean("splitScreens",!splitScreens()).apply(); protectionPopup.dismiss(); rebuildTasks(); show(Page.APPS); }); split.setSelected(on); split.setTextSize(12); split.setContentDescription("Split by screen, "+(on?"on":"off")); ((LinearLayout.LayoutParams)split.getLayoutParams()).leftMargin=dp(12); options.add(split); }
        for(String mode:new String[]{"cards","list","grid","fit"}){
            Button option=button(panel,mode.equals("cards")?"Cards":mode.equals("list")?"List":mode.equals("grid")?"Grid":"Fit all",()->{
                prefs().edit().putString("view",mode).apply(); protectionPopup.dismiss(); show(Page.APPS);
            }); options.add(option); option.setSelected(mode.equals(prefs().getString("view","fit"))); if(option.isSelected()){ first=option; cursor[0]=options.size()-1; }
        }

        for(Button option:options){ option.setMinHeight(dp(48)); option.setMinimumHeight(dp(48)); option.setPadding(dp(10),dp(3),dp(10),dp(3)); LinearLayout.LayoutParams size=(LinearLayout.LayoutParams)option.getLayoutParams(); size.topMargin=dp(2); size.bottomMargin=dp(2); }
        while(controls.size()>previous) controls.remove(controls.size()-1);
        GradientDrawable outline=rounded(theme.surface); outline.setStroke(dp(2),theme.muted); panel.setBackground(outline);
        protectionPopup=new PopupWindow(panel,Math.min(dp(340),getResources().getDisplayMetrics().widthPixels-dp(32)),-2,true);
        protectionPopup.setBackgroundDrawable(rounded(theme.surface)); protectionPopup.setOutsideTouchable(true); protectionPopup.setElevation(dp(16)); protectionPopup.showAsDropDown(tools.get(2),0,dp(6));
        if(controllerMode&&first!=null){ first.requestFocus(); first.setActivated(true); }
    }
    private void sortMenu(){
        List<Button> options=new ArrayList<>(); int[] cursor={0},axis={0};
        LinearLayout panel=new LinearLayout(this){
            private void move(int delta){ cursor[0]=Math.max(0,Math.min(options.size()-1,cursor[0]+delta)); for(int i=0;i<options.size();i++) options.get(i).setActivated(i==cursor[0]); options.get(cursor[0]).requestFocus(); }
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                setInputMode(true); int key=event.getKeyCode(),confirm=ControllerBindings.code(prefs(),"open"),back=ControllerBindings.code(prefs(),"exit");
                if(key==back||key==KeyEvent.KEYCODE_BACK){ if(event.getAction()==0) protectionPopup.dismiss(); return true; }
                if(key>=19&&key<=22){ if(event.getAction()==0) move(key==19||key==21?-1:1); return true; }
                if(key==confirm||key==23){ if(event.getAction()==0&&event.getRepeatCount()==0) options.get(cursor[0]).performClick(); return true; }
                return super.dispatchKeyEvent(event);
            }
            @Override public boolean onGenericMotionEvent(MotionEvent event){
                if(!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.onGenericMotionEvent(event);
                setInputMode(true); float x=event.getAxisValue(MotionEvent.AXIS_HAT_X),y=event.getAxisValue(MotionEvent.AXIS_HAT_Y);
                if(Math.abs(x)<.55f) x=event.getAxisValue(MotionEvent.AXIS_X); if(Math.abs(y)<.55f) y=event.getAxisValue(MotionEvent.AXIS_Y);
                float value=Math.abs(x)>Math.abs(y)?x:y; int next=value>.55f?1:value<-.55f?-1:0;
                if(next!=0&&next!=axis[0]) move(next); axis[0]=next; return true;
            }
            @Override public boolean dispatchTouchEvent(MotionEvent event){ if(event.getActionMasked()==0) setInputMode(false); return super.dispatchTouchEvent(event); }
        };
        panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(20),dp(16),dp(20),dp(16)); panel.setBackground(rounded(theme.surface));
        int previous=controls.size(); Button first=null;
        // Unsplit dual-screen layouts can group apps by screen (both, top, bottom) with the sort below inside each group; right-aligned like Split by screen.
        LinearLayout heading=new LinearLayout(this); heading.setGravity(Gravity.CENTER_VERTICAL); panel.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        TextView title=text(heading,"Sort apps",21,false); title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        if(screenList.size()>1&&!splitScreens()){ boolean on=prefs().getBoolean("sortByScreen",false); Button group=button(heading,"Group by screen · "+(on?"On":"Off"),()->{ prefs().edit().putBoolean("sortByScreen",!prefs().getBoolean("sortByScreen",false)).apply(); protectionPopup.dismiss(); reorder(); }); group.setSelected(on); group.setTextSize(12); group.setContentDescription("Group by screen, "+(on?"on":"off")); ((LinearLayout.LayoutParams)group.getLayoutParams()).leftMargin=dp(12); options.add(group); }
        for(String mode:new String[]{"recent","ram","alphabetical"}){
            Button option=button(panel,mode.equals("recent")?"Recent":mode.equals("ram")?"RAM size":"Alphabetical",()->{
                prefs().edit().putString("sort",mode).apply(); protectionPopup.dismiss(); updateSortCaption();reorder();
            }); options.add(option); option.setSelected(mode.equals(prefs().getString("sort","recent"))); if(option.isSelected()){ first=option; cursor[0]=options.size()-1; }
        }
        while(controls.size()>previous) controls.remove(controls.size()-1);
        GradientDrawable outline=rounded(theme.surface); outline.setStroke(dp(2),theme.muted); panel.setBackground(outline);
        protectionPopup=new PopupWindow(panel,Math.min(dp(340),getResources().getDisplayMetrics().widthPixels-dp(32)),-2,true);
        protectionPopup.setBackgroundDrawable(rounded(theme.surface)); protectionPopup.setOutsideTouchable(true); protectionPopup.setElevation(dp(16)); protectionPopup.showAsDropDown(tools.get(1),0,dp(6));
        if(controllerMode&&first!=null){ first.requestFocus(); first.setActivated(true); }
    }
    private void reorder(){ rebuildTasks(); }

    private void protectSelected(){
        if(dockZone&&dock!=null){ dock.selectedOptions(); return; }
        JSONObject task=selected(); if(task==null) return; boolean launcher=task.optBoolean("launcher"),mandatory=TaskOrder.mandatory(task);
        List<Button> options=new ArrayList<>(); int[] cursor={0},axis={0};
        LinearLayout panel=new LinearLayout(this){
            private void move(int delta){ cursor[0]=Math.max(0,Math.min(options.size()-1,cursor[0]+delta)); for(int i=0;i<options.size();i++) options.get(i).setActivated(i==cursor[0]); options.get(cursor[0]).requestFocus(); }
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                setInputMode(true); int key=event.getKeyCode(),a=ControllerBindings.code(prefs(),"open"),b=ControllerBindings.code(prefs(),"exit");
                if(key==b||key==KeyEvent.KEYCODE_BACK){ if(event.getAction()==0) protectionPopup.dismiss(); return true; }
                if(key>=19&&key<=22){ if(event.getAction()==0) move(key==19||key==21?-1:1); return true; }
                if(key==a||key==23){ if(event.getAction()==0&&event.getRepeatCount()==0) options.get(cursor[0]).performClick(); return true; } return super.dispatchKeyEvent(event);
            }
            @Override public boolean onGenericMotionEvent(MotionEvent event){
                if(!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.onGenericMotionEvent(event);
                setInputMode(true); float x=event.getAxisValue(MotionEvent.AXIS_HAT_X),y=event.getAxisValue(MotionEvent.AXIS_HAT_Y); if(Math.abs(x)<.55f) x=event.getAxisValue(MotionEvent.AXIS_X); if(Math.abs(y)<.55f) y=event.getAxisValue(MotionEvent.AXIS_Y);
                float value=Math.abs(x)>Math.abs(y)?x:y; int next=value>.55f?1:value<-.55f?-1:0; if(next!=0&&next!=axis[0]) move(next); axis[0]=next; return true;
            }
            @Override public boolean dispatchTouchEvent(MotionEvent event){ if(event.getActionMasked()==0) setInputMode(false); return super.dispatchTouchEvent(event); }
        };
        panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(20),dp(14),dp(20),dp(14)); panel.setBackground(rounded(theme.surface));
        text(panel,task.optString("label"),21,false);
        note(panel,launcher?"Choose whether close actions skip this launcher. Android may reopen its default HOME launcher.":mandatory?"Required keyboard or system-service protection.":"Protected apps are skipped by close actions. Your choice is saved.");
        int previous=controls.size();
        Button toggle=button(panel,mandatory?"Always protected · Close":locked(task)?"Unlock app":"Protect app",()->{
            if(!mandatory){
                String name=task.optString("package"); Set<String> manual=protectedApps();
                if(manual.contains(name)) manual.remove(name); else manual.add(name); prefs().edit().putStringSet("protectedApps",manual).apply();
            }
            protectionPopup.dismiss(); updateSortCaption();reorder(); refresh();
        }); options.add(toggle);
        Drawable lock=getDrawable(R.drawable.ic_lock); if(lock!=null){ lock.setTint(theme.text); lock.setBounds(0,0,dp(22),dp(22)); toggle.setCompoundDrawables(lock,null,null,null); }
        if(task.optInt("windowCount",1)>1) options.add(button(panel,"Choose window",()->{ protectionPopup.dismiss(); windowGroup=task; detailsPage=0; show(Page.WINDOWS); }));
        if(launcher&&!mandatory) options.add(button(panel,"Restart launcher",()->{ protectionPopup.dismiss(); restartLauncher(task); }));
        options.add(button(panel,QuickAccess.read(prefs()).contains(task.optString("package"))?"Remove from Dock":"Pin to Dock",()->{ protectionPopup.dismiss(); pin(task.optString("package")); }));
        while(controls.size()>previous) controls.remove(controls.size()-1);
        GradientDrawable outline=rounded(theme.surface); outline.setStroke(dp(2),theme.muted); panel.setBackground(outline);
        scrollPopup(panel);
        protectionPopup=new PopupWindow(panel,Math.min(dp(400),getResources().getDisplayMetrics().widthPixels-dp(32)),-2,true); protectionPopup.setBackgroundDrawable(rounded(theme.surface)); protectionPopup.setOutsideTouchable(true); protectionPopup.setElevation(dp(16)); protectionPopup.setOnDismissListener(this::markSelection);
        protectionPopup.showAtLocation(root,Gravity.CENTER,0,0); if(controllerMode){ toggle.requestFocus(); toggle.setActivated(true); }
    }
    /** The screens differ in size and shape, so some apps restart when moved; say so once before the first move. */
    private void confirmMove(Runnable move){
        if(prefs().getBoolean("moveWarned",false)){ move.run(); return; }
        choice("Some apps restart when moved, because the screens are different sizes. Save game progress first.",new String[]{"Move","Cancel"},0,picked->{ if(picked!=0) return; prefs().edit().putBoolean("moveWarned",true).apply(); move.run(); });
    }
    /** Moves the selected card to the other screen (L1 or the Move button). */
    private void moveSelected(){
        JSONObject task=selected(); if(task==null) return; int to=ScreenSections.moveTarget(task,screenOrder);
        if(to<0){ Toast.makeText(this,"Only apps running on one screen can be moved",Toast.LENGTH_SHORT).show(); return; }
        confirmMove(()->moveTask(task,to));
    }
    /** Swaps the front app of the top and bottom screens, then closes like opening an app; with an app on only one screen, that app moves. The app coming to TaskDeck's screen moves last, so it gets focus there. */
    private void swapScreens(){ if(screenOrder.size()<2) return;
        int top=screenOrder.get(0),bottom=screenOrder.get(1); JSONObject upper=ScreenSections.front(rawTasks,top),lower=ScreenSections.front(rawTasks,bottom);
        if(upper==null&&lower==null){ Toast.makeText(this,"No apps to swap",Toast.LENGTH_SHORT).show(); return; }
        List<JSONObject> windows=new ArrayList<>(); List<Integer> targets=new ArrayList<>();
        if(upper!=null){ windows.add(upper); targets.add(bottom); } if(lower!=null){ windows.add(lower); targets.add(top); }
        if(windows.size()>1&&targets.get(0)==DisplayResolver.current(this)){ Collections.reverse(windows); Collections.reverse(targets); }
        confirmMove(()->moveWindows(windows,targets,()->stayOrClose("stayAfterSwap")));
    }
    private void moveTask(JSONObject task,int display){
        List<JSONObject> windows=new ArrayList<>(); JSONArray members=task.optJSONArray("members");
        if(members==null) windows.add(task); else for(int i=0;i<members.length();i++){ JSONObject member=members.optJSONObject(i); if(member!=null) windows.add(member); }
        moveWindows(windows,Collections.nCopies(windows.size(),display),()->stayOrClose("stayAfterMove"));
    }
    private void moveWindows(List<JSONObject> windows,List<Integer> targets,Runnable after){
        ITaskBackend backend=app.backend; if(backend==null||busy) return; busy=true;
        app.request("Move app",5000,()->{
            JSONObject result=new JSONObject();
            for(int i=0;i<windows.size();i++){ JSONObject window=windows.get(i); result=new JSONObject(backend.moveTask(window.optInt("id"),window.optString("package"),targets.get(i))); if(result.has("error")) break; }
            return result;
        },result->{
            busy=false; if(isDestroyed()||isFinishing()) return;
            if(result.has("error")){ Toast.makeText(this,result.optString("error"),Toast.LENGTH_LONG).show(); return; }
            after.run();
        });
    }
    /** After opening an app: close, as upstream, unless "Stay open after opening" is on; then, like a move, TaskDeck takes focus back and stays in front on its own screen (even over an app opened there). */
    private void opened(int display){ stayOrClose("stayAfterOpen"); }
    /** Closes TaskDeck unless the "Stay open after" setting is on; staying, TaskDeck takes focus back and stays in front on its own screen. */
    private void stayOrClose(String key){
        if(prefs().getBoolean(key,false)&&screenOrder.size()>1){ refocus(); refresh(); return; }
        finish();
    }
    /** Android focuses a moved task's screen and brings it to the front; take focus back on TaskDeck's screen, keeping the page and selection. */
    /** Turning "Use external display" off while TaskDeck is on that display moves it back to the main one, since Android would keep reopening it there. */
    private void leaveExternalDisplay(){
        try { startActivity(new Intent(this,SwitcherActivity.class).putExtra("refocus",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),DisplayResolver.on(android.view.Display.DEFAULT_DISPLAY)); }
        catch(RuntimeException failure){ android.util.Log.w("TaskDeckDisplay","Could not move TaskDeck back to the main display",failure); }
    }
    private void refocus(){
        try { startActivity(new Intent(this,SwitcherActivity.class).putExtra("refocus",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),DisplayResolver.on(DisplayResolver.current(this))); }
        catch(RuntimeException failure){ android.util.Log.w("TaskDeckDisplay","Could not refocus TaskDeck",failure); }
    }
    private void restartLauncher(JSONObject task){
        ITaskBackend backend=app.backend; if(backend==null||busy) return; busy=true; catalogGeneration++; long before=available();
        app.request("Stop launcher for restart",6000,()->{ configureBackend(backend); return new JSONObject(backend.stopLauncher(task.optString("package"),true)); },result->{
            busy=false; if(isDestroyed()) return;
            if(result.has("error")){ app.lastOperation=OperationResults.report(new JSONArray().put(OperationResults.item(task,"Restart launcher",result))); feedback=app.lastOperation.optString("summary"); updateStatus(); updateOperationInfo(); return; }
            JSONArray values=result.optJSONArray("previousPids"); int[] previous=null; if(values!=null){ previous=new int[values.length()]; for(int i=0;i<previous.length;i++) previous[i]=values.optInt(i); }
            Intent launch=getPackageManager().getLaunchIntentForPackage(task.optString("package")); if(launch==null) launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(task.optString("package"));
            try { startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); app.verifyRestart(backend,task,previous,before); finish(); }
            catch(RuntimeException denied){ app.lastOperation=OperationResults.report(new JSONArray().put(OperationResults.item(task,"Restart launcher",BackendRequests.error("Cannot reopen launcher: "+denied.getClass().getSimpleName())))); feedback=app.lastOperation.optString("summary"); updateStatus(); updateOperationInfo(); }
        });
    }
    private void updateOperationInfo(){ if(operationInfo!=null) operationInfo.setVisibility(View.GONE); }

    private void remove(List<JSONObject> snapshot,int destination){
        ITaskBackend backend=app.backend; if(busy)return;if(backend==null&&!snapshot.isEmpty()){showInline("Shizuku disconnected · Refresh to reconnect");return;} busy=true; catalogGeneration++; long before=available();
        feedback="Closing "+snapshot.size()+" window(s)…"; updateStatus(); JSONObject suspended=resumable(),previous=suspended!=null&&snapshot.stream().noneMatch(t->suspended.optString("package").equals(t.optString("package")))?suspended:entryTask;
        List<JSONObject> progress=Collections.synchronizedList(new ArrayList<>());
        long timeout=Math.min(60000,8000+snapshot.size()*1600L),deadline=SystemClock.uptimeMillis()+timeout;
        app.request("Close apps",timeout,()->{
            JSONArray items=new JSONArray(); Set<String> stopped=new HashSet<>(),attempted=new HashSet<>();
            for(JSONObject task:snapshot){
                if(Thread.currentThread().isInterrupted()||SystemClock.uptimeMillis()>=deadline) break;
                if(task.optBoolean("launcher")&&!stopped.add(task.optString("package"))) continue;
                attempted.add(task.optInt("id")+":"+task.optString("package"));JSONObject result;
                try { configureBackend(backend); result=new JSONObject(task.optBoolean("launcher")?backend.stopLauncher(task.optString("package"),false):backend.removeTask(task.optInt("id"),task.optString("package"))); }
                catch(Exception failure){ result=BackendRequests.error(failure.getClass().getSimpleName()+": "+String.valueOf(failure.getMessage())).put("uncertain",true); }
                result=CloseRetry.retry(backend,task,result,deadline,()->{configureBackend(backend);return null;});
                JSONObject item=OperationResults.item(task,task.optBoolean("launcher")?"Stop launcher":"Close window",result); items.put(item); progress.add(item);
            }for(JSONObject task:snapshot)if(!attempted.contains(task.optInt("id")+":"+task.optString("package"))&&!(task.optBoolean("launcher")&&stopped.contains(task.optString("package")))){JSONObject item=OperationResults.item(task,"Not attempted",new JSONObject().put("uncertain",true).put("warning","Batch stopped before this window"));items.put(item);progress.add(item);} return OperationResults.report(items);
        },report->{
            busy=false;
            if(report.has("error")){
                JSONArray completed; synchronized(progress){ completed=new JSONArray(new ArrayList<>(progress)); }
                Set<String> known=new HashSet<>(),launchers=new HashSet<>(); for(int i=0;i<completed.length();i++){ JSONObject item=completed.optJSONObject(i); if(item!=null){ known.add(item.optInt("id")+":"+item.optString("package")); if(item.optString("action").equals("Stop launcher")) launchers.add(item.optString("package")); } }
                int unknown=0; for(JSONObject task:snapshot) if(!known.contains(task.optInt("id")+":"+task.optString("package"))&&!launchers.contains(task.optString("package"))){ completed.put(OperationResults.item(task,"Outcome unknown",report)); unknown++; }
                if(unknown==0) completed.put(OperationResults.item(new JSONObject(Collections.singletonMap("label","Connection outcome unknown")),"Close apps",report)); report=OperationResults.report(completed);
            }
            app.lastOperation=report; int done=report.optInt("confirmed"); if(done>0){ app.reportMemoryResult(done,before); if(prefs().getBoolean("vibrateClose",false)){android.os.Vibrator vibrator=(android.os.Vibrator)getSystemService(VIBRATOR_SERVICE);if(vibrator!=null&&vibrator.hasVibrator())vibrator.vibrate(android.os.VibrationEffect.createOneShot(20,35));} }
            if(isDestroyed()) return; feedback=report.optInt("failed")>0||report.optInt("unverified")>0?failedSummary(report):""; updateStatus(); updateOperationInfo();
            if(destination!=0){
                if(report.optInt("failed")>0||report.optInt("unverified")>0)Toast.makeText(this,failedSummary(report),Toast.LENGTH_LONG).show();
                app.flushMemoryFeedback();
                if(destination==2&&previous!=null&&backend!=null&&!previous.optBoolean("home")){ returnToPrevious(backend,previous); return; }
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish();
            } else refresh();
        });
    }
    private void returnToPrevious(ITaskBackend backend,JSONObject previous){
        busy=true; int screen=reopenScreen(previous); app.request("Return to previous app",5000,()->new JSONObject(openRecent(backend,previous,screen)),result->{
            busy=false; if(isDestroyed()) return; if(!result.has("error")) finish(); else {Toast.makeText(this,"Could not return to previous app",Toast.LENGTH_SHORT).show();startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));finish();}
        });
    }

    private void accessibleForms(){if(getResources().getConfiguration().fontScale<=1.25||dockConfig(page)||formMain==null||page==Page.APPS||page==Page.PICKER)return;for(LinearLayout pane:new LinearLayout[]{formMain,formInfo})if(pane!=null&&inside(pane,root)&&pane.getParent() instanceof LinearLayout){LinearLayout parent=(LinearLayout)pane.getParent();int index=parent.indexOfChild(pane);ViewGroup.LayoutParams params=pane.getLayoutParams();parent.removeView(pane);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);parent.addView(scroll,index,params);scroll.addView(pane,new ScrollView.LayoutParams(-1,-2));}}
    private void showInline(String message){feedback=message;if(status==null||!inside(status,root)){status=smallNote(root,message);root.removeView(status);root.addView(status,Math.min(1,root.getChildCount()));}updateStatus();}
    private void refreshOrConnect(){if(app.backend==null){showInline("Connecting to Shizuku…");app.connect(true);}else refresh();}
    private void updateActionAvailability(){if(page!=Page.APPS)return;for(Button b:controls)if(b.getTag() instanceof String){String tag=(String)b.getTag();if(tag.equals("action:open")||tag.equals("action:close"))b.setEnabled(app.backend!=null&&!tasks.isEmpty());}}
    private boolean failedPackage(String pkg){JSONObject report=app.lastOperation;if(report==null)return false;JSONArray items=report.optJSONArray("items");if(items!=null)for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item!=null&&pkg.equals(item.optString("package"))&&!"confirmed".equals(item.optString("status")))return true;}return false;}
    private String failedSummary(JSONObject report){List<String> names=new ArrayList<>();JSONArray items=report.optJSONArray("items");if(items!=null)for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item!=null&&!"confirmed".equals(item.optString("status"))&&!names.contains(item.optString("label")))names.add(item.optString("label"));}return "Could not confirm close: "+String.join(", ",names.subList(0,Math.min(3,names.size())))+(names.size()>3?" +"+(names.size()-3)+" more":"");}
    private void rememberDock(){if(QuickAccess.read(prefs()).isEmpty())return;undoDock=new ArrayList<>(QuickAccess.read(prefs()));undoStyle=prefs().getString("dockStyle","thumb");undoSwap=prefs().getBoolean("dockSwapSides",false);undoUntil=SystemClock.elapsedRealtime()+10000;main.removeCallbacks(undoExpiry);main.postDelayed(undoExpiry,10000);}
    private void discardDockUndo(){undoExpiry.run();main.removeCallbacks(undoExpiry);}
    private void addUndoBar(){if(undoDock==null||SystemClock.elapsedRealtime()>=undoUntil)return;if(undoButton!=null){controls.remove(undoButton);tools.remove(undoButton);ViewGroup parent=(ViewGroup)undoButton.getParent();if(parent!=null)parent.removeView(undoButton);}undoButton=compactButton(button(root,"Undo Dock change",this::undoDockChange));root.removeView(undoButton);root.addView(undoButton,Math.min(1,root.getChildCount()));if(page==Page.APPS&&!tools.isEmpty())tools.add(Math.max(0,tools.indexOf(findSettingsTool())),undoButton);}
    private void undoDockChange(){if(undoDock==null||SystemClock.elapsedRealtime()>=undoUntil){discardDockUndo();return;}List<String> restored=new ArrayList<>(undoDock);prefs().edit().putString("dockStyle",undoStyle).putBoolean("dockSwapSides",undoSwap).apply();QuickAccess.save(prefs(),restored);discardDockUndo();if(pickerActive())fillPicker();else show(page);}
    private void backupPage(){formPage("Settings backup");LinearLayout fileActions=row(formMain);button(fileActions,"Export settings",()->chooseSettingsFile(true)).setEnabled(!backupBusy);button(fileActions,"Import settings",()->chooseSettingsFile(false)).setEnabled(!backupBusy);smallNote(formMain,"Local JSON file. Android permissions are never included.");if(!backupMessage.isEmpty())smallNote(formMain,backupMessage);if(pendingImport==null){smallNote(formInfo,"Choose a backup to preview before applying it. Nothing changes until Apply import. Omitted values reset to defaults.");return;}List<String> rows=backupPreviewRows();int pageSize=compactDock()?3:5;int pages=Math.max(1,(rows.size()+pageSize-1)/pageSize);importPage=Math.max(0,Math.min(importPage,pages-1));text(formInfo,"Import preview · "+(importPage+1)+" / "+pages,16,false);for(int i=importPage*pageSize;i<Math.min(rows.size(),importPage*pageSize+pageSize);i++){smallNote(formInfo,rows.get(i));}LinearLayout applyActions=row(formMain);button(applyActions,"Apply import",this::applyImport).setEnabled(!backupBusy);button(applyActions,"Cancel import",()->{backupGeneration++;backupBusy=false;pendingImport=null;backupMessage="Import canceled";show(Page.BACKUP);});LinearLayout nav=row(root);pagePrevious=pagingButton(nav,"page_previous","Previous page",()->{importPage--;show(Page.BACKUP);});pagePrevious.setEnabled(importPage>0);View gap=new View(this);nav.addView(gap,new LinearLayout.LayoutParams(0,1,1));pageNext=pagingButton(nav,"page_next","Next page",()->{importPage++;show(Page.BACKUP);});pageNext.setEnabled(importPage+1<pages);}
    private List<String> backupPreviewRows(){List<String> keys=new ArrayList<>();pendingImport.keys().forEachRemaining(keys::add);Collections.sort(keys);List<String> rows=new ArrayList<>();for(String key:keys){Object value=pendingImport.opt(key);if(key.equals("quickAccess")||value instanceof JSONArray){try{JSONArray apps=value instanceof JSONArray?(JSONArray)value:new JSONArray(String.valueOf(value));if(apps.length()==0)rows.add(backupLabel(key)+": None");for(int i=0;i<apps.length();i++)rows.add((key.equals("quickAccess")?"Dock #"+(i+1):backupLabel(key))+": "+launchLabel(apps.getString(i)));}catch(JSONException invalid){rows.add("Invalid app list");}}else rows.add(backupLabel(key)+": "+backupValue(key,value));}return rows;}
    private String backupLabel(String key){if(key.equals("psLabels"))return "PlayStation labels";if(key.equals("swapped"))return "Swapped buttons";if(key.equals("shortcutChord"))return "Deck shortcut";if(key.equals("quickSwitchChord"))return "Quick Swap Apps buttons";if(key.equals("quickSwitchEnabled"))return "Quick Swap Apps";if(key.equals("exitAfterBulk"))return "Exit after clearing";if(key.startsWith("map_")){String action=key.substring(4);int i=Arrays.asList(ControllerBindings.ACTIONS).indexOf(action);return i>=0?ControllerBindings.NAMES[i]:action.equals("page_previous")?"Previous page":"Next page";}String text=key.replaceAll("([a-z])([A-Z])","$1 $2");return Character.toUpperCase(text.charAt(0))+text.substring(1);}
    private String backupValue(String key,Object value){if(value instanceof Boolean)return (Boolean)value?"On":"Off";if(key.equals("quickAccess")||value instanceof JSONArray){try{JSONArray array=value instanceof JSONArray?(JSONArray)value:new JSONArray(String.valueOf(value));List<String> names=new ArrayList<>();for(int i=0;i<array.length();i++)names.add(launchLabel(array.getString(i)));return names.isEmpty()?"None":String.join(", ",names);}catch(JSONException invalid){return "Invalid list";}}if(key.endsWith("Chord"))return ShortcutKeys.labels(ShortcutKeys.decode(String.valueOf(value)));if(key.startsWith("map_"))return ControllerBindings.label(pendingImport.optBoolean("psLabels"),pendingImport.optBoolean("swapped"),(Integer)value);if(key.equals("dockSize")||key.equals("dockIconSize"))return value+"%";if(key.equals("taskIconLook")||key.equals("dockIconLook"))return lookCaption(String.valueOf(value)).replace('\n',' ');String text=String.valueOf(value);if(key.equals("dockStyle"))return text.equals("thumb")?"Thumb corners":text.equals("floating")?"Floating":"Shelf";if(key.equals("dockBehavior"))return text.equals("always")?"Always visible":"Reveal on focus";return text;}
    private void chooseSettingsFile(boolean export){if(!export){backupGeneration++;pendingImport=null;importPage=0;}try{Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");if(export)intent.putExtra(Intent.EXTRA_TITLE,"TaskDeck-settings.json");startActivityForResult(intent,export?4001:4002);}catch(ActivityNotFoundException missing){backupMessage="No Android document picker available";show(Page.BACKUP);}}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=4001&&request!=4002)return;if(result!=RESULT_OK||data==null||data.getData()==null){backupMessage="File selection canceled";if(page==Page.BACKUP)show(Page.BACKUP);return;}android.net.Uri uri=data.getData();int generation=++backupGeneration;backupBusy=true;backupMessage=request==4001?"Exporting…":"Reading backup…";if(page==Page.BACKUP)show(Page.BACKUP);final String exported;try{exported=request==4001?SettingsBackup.export(prefs()).toString(2):null;}catch(JSONException invalid){backupBusy=false;backupMessage="Export failed";show(Page.BACKUP);return;}
        app.requestMemory("Settings file",10000,()->{if(request==4001){byte[] bytes=exported.getBytes(java.nio.charset.StandardCharsets.UTF_8);if(bytes.length>SettingsBackup.MAX_BYTES)throw new java.io.IOException("Backup exceeds 64 KB");try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("Cannot open file");out.write(bytes);}return new JSONObject().put("exported",true);}try(java.io.InputStream in=getContentResolver().openInputStream(uri);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){if(in==null)throw new java.io.IOException("Cannot open file");byte[] buffer=new byte[2048];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>SettingsBackup.MAX_BYTES)throw new java.io.IOException("Backup exceeds 64 KB");out.write(buffer,0,n);}return new JSONObject().put("settings",SettingsBackup.validate(out.toString("UTF-8")));}},value->{if(generation!=backupGeneration||isDestroyed())return;backupBusy=false;if(value.has("error")){backupMessage="File could not be used: "+value.optString("error");pendingImport=null;}else if(value.optBoolean("exported"))backupMessage="Settings exported";else{pendingImport=value.optJSONObject("settings");importPage=0;backupMessage="Review values. Omitted values reset to defaults; Android grants are unchanged.";}if(page==Page.BACKUP)show(Page.BACKUP);});}
    private void applyImport(){if(pendingImport==null||backupBusy)return;try{SettingsBackup.apply(prefs(),pendingImport);ControllerBindings.reserveStart(prefs());discardDockUndo();pendingImport=null;backupMessage="Settings imported. Check controller calibration on this device.";show(Page.BACKUP);}catch(JSONException invalid){backupMessage="Import rejected: "+invalid.getMessage();show(Page.BACKUP);}}
    private void notificationPermission(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);
        else { feedback=notificationsAllowed()?"Notifications enabled":"Notifications blocked in Android settings"; updateStatus(); }
    }
    private boolean notificationsAllowed(){ return (Build.VERSION.SDK_INT<33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)&&getSystemService(NotificationManager.class).areNotificationsEnabled(); }
    private boolean notificationsAllowed(String channel){ NotificationChannel value=getSystemService(NotificationManager.class).getNotificationChannel(channel); return notificationsAllowed()&&(value==null||value.getImportance()!=NotificationManager.IMPORTANCE_NONE); }
    private boolean shortcutVisible(){ for(android.service.notification.StatusBarNotification item:getSystemService(NotificationManager.class).getActiveNotifications()) if(item.getId()==1) return true; return false; }

    private void shortcutNotification(){
        if(!notificationsAllowed()){ prefs().edit().putBoolean("pendingNotificationShortcut",true).apply(); notificationPermission(); return; }
        NotificationManager manager=getSystemService(NotificationManager.class); manager.createNotificationChannel(new NotificationChannel("switcher","TaskDeck shortcut",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,SwitcherActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        manager.notify(1,new Notification.Builder(this,"switcher").setSmallIcon(R.drawable.ic_tasks).setContentTitle("TaskDeck").setContentText("Open your app deck").setContentIntent(open).setOngoing(true).build());
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants); if(code!=1) return;
        boolean granted=grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED;
        boolean shortcut=prefs().getBoolean("pendingNotificationShortcut",false); prefs().edit().remove("pendingNotificationShortcut").apply();
        if(granted&&shortcut) shortcutNotification();
        if(prefs().getBoolean("pendingRamFeedbackTest",false)){ prefs().edit().remove("pendingRamFeedbackTest").apply(); app.testMemoryFeedback(); }
        if(page==Page.SETUP||page==Page.SETTINGS) show(page); feedback=granted?"Notification permission granted":"Notification permission denied"; updateStatus();
    }
    private void back(){
        if(page==Page.SETTINGS&&controllerMode&&controlIndex>=0&&controlIndex<controls.size()&&inside(controls.get(controlIndex),formInfo)){ focusControl(1+settingsCategory); return; }
        if(page==Page.APPS) exitSwitcher();
        else if(page==Page.BACKUP){backupGeneration++;backupBusy=false;pendingImport=null;show(Page.SETTINGS);}
        else if(page==Page.RESULTS) show(Page.SETTINGS);
        else if(page==Page.SETTINGS||page==Page.WINDOWS||page==Page.MEMORY||page==Page.COMPLETE) show(Page.APPS);
        else if(page==Page.PICKER) show(pickerReturn);
        else if(page==Page.BIND) show(ControllerBindings.paging(bindingAction)?Page.PAGING:Page.MAPPING);
        else if(page==Page.PAGING) show(Page.MAPPING);
        else if(dockConfig(page)) show(Page.SETTINGS);
        else if(page==Page.ACCENT){ settingsCategory=2; show(Page.SETTINGS); }
        else if(page==Page.CHORD) show(prefs().getBoolean("setupComplete",false)?Page.SHORTCUTS:Page.SETUP);
        else if(page==Page.SETUP){ if(inlineCapture||inlineConfirm){inlineCapture=false;inlineConfirm=false;show(Page.SETUP);return;} if(setupStep>0){ setupStep--; show(Page.SETUP); } else finish(); }
        else show(prefs().getBoolean("setupComplete",false)?Page.SETTINGS:Page.SETUP);
    }
    private void focusMode(View view,boolean controller){
        if(view instanceof Button||cards.contains(view)||dock!=null&&dock.items.contains(view)){ view.setFocusableInTouchMode(controller); if(!controller) view.setActivated(false); }
        if(view instanceof ViewGroup) for(int i=0;i<((ViewGroup)view).getChildCount();i++) focusMode(((ViewGroup)view).getChildAt(i),controller);
    }
    private void setInputMode(boolean controller){
        if(controllerMode==controller) return; boolean searching=pickerActive()&&pickerSearch!=null&&pickerSearch.hasFocus(); controllerMode=controller;
        if(root!=null){View hint=root.findViewWithTag("dockPreviewHint");if(hint instanceof TextView)((TextView)hint).setText(previewHint());}
        if(root!=null){ focusMode(root,controller); if(!controller){ stopStick(); for(Button button:controls) button.setActivated(false); View focus=getCurrentFocus(); if(focus!=null) focus.clearFocus(); root.requestFocus(); } }
        if(protectionPopup!=null&&protectionPopup.isShowing()){ View panel=protectionPopup.getContentView(); focusMode(panel,controller); if(!controller) panel.clearFocus(); }
        if(controller&&searching){ pickerSearch.requestFocus(); return; }
        if(controller && protectionPopup!=null&&protectionPopup.isShowing()) focusFirstButton(protectionPopup.getContentView());
        else if(controller && page==Page.APPS) markSelection();
        else if(controller && !(getCurrentFocus() instanceof Button) && !(getCurrentFocus() instanceof EditText)) focusControl(controlIndex<0?0:controlIndex);
    }
    private boolean focusFirstButton(View view){ if(view instanceof Button&&view.isEnabled()){ view.requestFocus(); return true; } if(view instanceof ViewGroup) for(int i=0;i<((ViewGroup)view).getChildCount();i++) if(focusFirstButton(((ViewGroup)view).getChildAt(i))) return true; return false; }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN) setInputMode(false);
        boolean outside=false; QuickAccessDock before=dock;
        if(event.getActionMasked()==MotionEvent.ACTION_UP&&before!=null&&before.isExpanded()&&"focus".equals(prefs().getString("dockBehavior","always"))){ android.graphics.Rect bounds=new android.graphics.Rect(); before.getGlobalVisibleRect(bounds); outside=!bounds.contains((int)event.getRawX(),(int)event.getRawY()); }
        if(page==Page.SETUP&&setupStep==5&&pickerRows!=null){if(event.getActionMasked()==MotionEvent.ACTION_DOWN){android.graphics.Rect bounds=new android.graphics.Rect();pickerRows.getGlobalVisibleRect(bounds);protectionDrag=bounds.contains((int)event.getRawX(),(int)event.getRawY());protectionTouchX=event.getRawX();protectionTouchY=event.getRawY();}if(event.getActionMasked()==MotionEvent.ACTION_UP&&protectionDrag){float dx=event.getRawX()-protectionTouchX,dy=event.getRawY()-protectionTouchY;protectionDrag=false;if(Math.abs(dx)>dp(48)&&Math.abs(dx)>Math.abs(dy)*1.4f){MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();pickerTurn(dx<0?1:-1);return true;}}}
        boolean handled=super.dispatchTouchEvent(event); if(outside&&dock==before){ dockZone=false; before.expand(false); } return handled;
    }

    @Override public void onBackPressed(){ back(); }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        int key=event.getKeyCode();
        if(ShortcutKeys.eligible(event)||key>=19&&key<=23) setInputMode(true);
        int a=ControllerBindings.code(prefs(),"open"),b=ControllerBindings.code(prefs(),"exit"),x=ControllerBindings.code(prefs(),"close"),y=ControllerBindings.code(prefs(),"clear");
        if(page==Page.SETUP&&inlineConfirm&&(key==96||key==97)){record(event);return true;}
        if(page==Page.SETUP&&inlineCapture&&shortcutServiceEnabled()){boolean reservedSetup=key>=19&&key<=23||key==a||key==b||key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_BUTTON_START||key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1;if(!reservedSetup&&ShortcutKeys.eligible(event)){record(event);return true;}}
        if(page==Page.COMPLETE&&(key==a||key==KeyEvent.KEYCODE_DPAD_CENTER)){ if(event.getAction()==0&&event.getRepeatCount()==0) finishSetupAnimation(); return true; }
        if(page==Page.BIND&&ControllerBindings.paging(bindingAction)&&(key==a||key==b)){ if(event.getAction()==0&&event.getRepeatCount()==0) show(Page.PAGING); return true; }
        if(page==Page.BIND&&key==KeyEvent.KEYCODE_BUTTON_START){feedback="Start is reserved for Settings";updateStatus();return true;}
        if(page==Page.BIND&&ControllerBindings.BUTTONS.contains(key)){ if(event.getAction()==0&&event.getRepeatCount()==0){ if(ControllerBindings.paging(bindingAction)&&(key==a||key==b)){ feedback="Confirm and Back remain reserved"; updateStatus(); return true; } ControllerBindings.assign(prefs(),bindingAction,key); show(ControllerBindings.paging(bindingAction)?Page.PAGING:Page.MAPPING); } return true; }
        if(page==Page.CHORD && key==KeyEvent.KEYCODE_BUTTON_START && heldKeys.isEmpty() && !capturedKeys.isEmpty()){
            if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0 && saveChord.isEnabled()) saveChord.performClick(); return true;
        }
        boolean reserved=key>=19&&key<=23 || key==a || key==b || key==KeyEvent.KEYCODE_BACK || key==KeyEvent.KEYCODE_BUTTON_START;
        if((page==Page.CONFIRM&&(key==96||key==97) || page==Page.CHORD&&!reserved) && ShortcutKeys.eligible(event)){ record(event); return true; }
        if(page==Page.SETUP&&setupStep==5&&key==KeyEvent.KEYCODE_BUTTON_START){if(event.getAction()==0&&event.getRepeatCount()==0)setupNext.performClick();return true;}
        if(page==Page.SETUP&&(key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1)){
            if(event.getAction()==0&&event.getRepeatCount()==0){ Button target=setupStep==5?(key==KeyEvent.KEYCODE_BUTTON_L1?pickerPrevious:pickerNext):(key==KeyEvent.KEYCODE_BUTTON_L1?setupPrevious:setupNext); if(target!=null&&target.isEnabled()) target.performClick(); } return true;
        }
        if((page==Page.PICKER||page==Page.RESULTS||page==Page.WINDOWS||page==Page.MEMORY||page==Page.BACKUP)&&key!=a&&key!=b&&(key==ControllerBindings.code(prefs(),"page_previous")||key==ControllerBindings.code(prefs(),"page_next"))){ if(event.getAction()==0&&event.getRepeatCount()==0){ Button target=key==ControllerBindings.code(prefs(),"page_previous")?pagePrevious:pageNext; if(target!=null&&target.isEnabled()) target.performClick(); } return true; }
        if(pickerActive()&&pickerSearch!=null&&pickerSearch.hasFocus()){
            if(key==KeyEvent.KEYCODE_DPAD_DOWN){ if(event.getAction()==0){ getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(pickerSearch.getWindowToken(),0); pickerSearch.clearFocus(); if(!pickerOptions.isEmpty()) focusControl(controls.indexOf(pickerOptions.get(0)));else focusControl(controls.indexOf(pickerClearQuery)); } return true; }
            if(key!=b&&key!=KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event);
        }
        if(key==KeyEvent.KEYCODE_BUTTON_START&&page!=Page.SETUP&&page!=Page.CHORD&&page!=Page.BIND&&page!=Page.CONFIRM){if(event.getAction()==0&&event.getRepeatCount()==0&&page!=Page.SETTINGS)show(Page.SETTINGS);return true;}
        if(key==b){ if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0) back(); return true; }
        if(page==Page.APPS){
            if(key==ControllerBindings.code(prefs(),"others")){ if(event.getAction()==0&&event.getRepeatCount()==0) closeOthers(); return true; }
            if(key==ControllerBindings.code(prefs(),"options")){ if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0 && !toolZone) protectSelected(); return true; }
            if(screenOrder.size()>1&&key==ControllerBindings.code(prefs(),"move")){ if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0&&!toolZone&&!dockZone) moveSelected(); return true; }
            if(screenOrder.size()>1&&key==ControllerBindings.code(prefs(),"swap")){ if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0) swapScreens(); return true; }
            if(key>=KeyEvent.KEYCODE_DPAD_UP && key<=KeyEvent.KEYCODE_DPAD_RIGHT){
                if(event.getAction()==KeyEvent.ACTION_DOWN) navigate(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:key==KeyEvent.KEYCODE_DPAD_RIGHT?1:key==KeyEvent.KEYCODE_DPAD_UP?-2:2); return true;
            }
            if(key==a || key==x || key==y || key==KeyEvent.KEYCODE_DPAD_CENTER){
                if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0){
                    if(key==a || key==KeyEvent.KEYCODE_DPAD_CENTER){ if(toolZone&&!tools.isEmpty()) tools.get(Math.max(0,Math.min(toolIndex,tools.size()-1))).performClick(); else openSelected(); }
                    else { if(key==y) closeAll(); else if(!toolZone) closeSelected(); }
                } return true;
            }
        } else {
            if(key==a || key==KeyEvent.KEYCODE_DPAD_CENTER){
                if(event.getAction()==0&&event.getRepeatCount()==0){ if(controlIndex<0) pageNavigate(1); if(controlIndex>=0&&controlIndex<controls.size()&&controls.get(controlIndex).isEnabled()) controls.get(controlIndex).performClick(); } return true;
            }
            if(key>=KeyEvent.KEYCODE_DPAD_UP && key<=KeyEvent.KEYCODE_DPAD_RIGHT){
                if(event.getAction()==KeyEvent.ACTION_DOWN) navigate(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:key==KeyEvent.KEYCODE_DPAD_RIGHT?1:key==KeyEvent.KEYCODE_DPAD_UP?-2:2); return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    private void focusControl(int index){
        if(index<0||index>=controls.size()) return;
        if(dockConfig(page)&&!controls.get(index).isEnabled()){android.view.ViewParent group=controls.get(index).getParent();int nearest=-1,distance=Integer.MAX_VALUE;for(int i=0;i<controls.size();i++)if(controls.get(i).isEnabled()&&controls.get(i).getParent()==group&&Math.abs(i-index)<distance){nearest=i;distance=Math.abs(i-index);}if(nearest<0)return;index=nearest;}controlIndex=index;
        for(int i=0;i<controls.size();i++) controls.get(i).setActivated(controllerMode&&i==index);
        Button target=controls.get(index); target.requestFocus(); target.requestRectangleOnScreen(new android.graphics.Rect(0,0,target.getWidth(),target.getHeight()),false);
    }
    private void navigateDockSettings(int direction){
        if(controls.isEmpty())return;if(controlIndex<0||controlIndex>=controls.size()){focusControl(0);return;}View from=controls.get(controlIndex);int[] xy=new int[2];from.getLocationOnScreen(xy);float x=xy[0]+from.getWidth()/2f,y=xy[1]+from.getHeight()/2f;int best=-1;double score=Double.MAX_VALUE;
        for(int i=0;i<controls.size();i++){View to=controls.get(i);if(i==controlIndex||!to.isEnabled()||!to.isShown())continue;int[] pos=new int[2];to.getLocationOnScreen(pos);float dx=pos[0]+to.getWidth()/2f-x,dy=pos[1]+to.getHeight()/2f-y,major=(direction==1?dx:direction==-1?-dx:direction==2?dy:-dy),minor=Math.abs(Math.abs(direction)==1?dy:dx);if(major<4)continue;boolean overlap=Math.abs(direction)==1?pos[1]<xy[1]+from.getHeight()&&pos[1]+to.getHeight()>xy[1]:pos[0]<xy[0]+from.getWidth()&&pos[0]+to.getWidth()>xy[0];double value=(overlap?0:10000)+major+minor*.2;if(value<score){score=value;best=i;}}
        if(best>=0){focusControl(best);View target=controls.get(best);target.requestRectangleOnScreen(new android.graphics.Rect(0,0,target.getWidth(),target.getHeight()),false);}
    }
    private void pageNavigate(int delta){
        if(controls.isEmpty()) return; int next=controlIndex<0?0:Math.max(0,Math.min(controls.size()-1,controlIndex+delta));
        while(!controls.get(next).isEnabled() && next+delta>=0 && next+delta<controls.size()) next+=delta;
        if(controls.get(next).isEnabled()) focusControl(next);
    }
    private Button findSettingsTool(){ for(Button tool:tools) if(android.text.TextUtils.equals("Settings",tool.getContentDescription())) return tool; return tools.get(0); }
    private boolean inside(View view,ViewGroup parent){ for(android.view.ViewParent p=view.getParent();p instanceof View;p=p.getParent()) if(p==parent) return true; return false; }
    private void navigate(int direction){
        if(page!=Page.APPS){
            if(pickerActive()&&controlIndex>=0&&controlIndex<controls.size()&&pickerOptions.contains(controls.get(controlIndex))){int index=pickerOptions.indexOf(controls.get(controlIndex)),next=index;if(setupProtection&&direction==1&&(index%4==3||index==pickerOptions.size()-1)&&pickerNext.isEnabled()){int row=index/4;pickerTurn(1);focusControl(controls.indexOf(pickerOptions.get(Math.min(row*4,pickerOptions.size()-1))));return;}if(setupProtection&&direction==-1&&index%4==0&&pickerPrevious.isEnabled()){int row=index/4;pickerTurn(-1);focusControl(controls.indexOf(pickerOptions.get(Math.min(row*4+3,pickerOptions.size()-1))));return;}if(direction==-2){if(index<4){if(setupProtection){focusControl(controls.indexOf(pickerSearchButton));}else{pickerSearch.requestFocus();controlIndex=-1;}return;}next-=4;}else if(direction==2){if(index+4>=pickerOptions.size()){focusControl(controls.indexOf(setupProtection?setupNext:pickerPrevious));return;}next+=4;}else if(direction==-1&&index%4>0)next--;else if(direction==1&&index%4<3&&index+1<pickerOptions.size())next++;focusControl(controls.indexOf(pickerOptions.get(next)));return;}
            if(dockConfig(page)){navigateDockSettings(direction);return;}
            if(page==Page.SETUP&&setupStep==3&&direction==1&&controlIndex>=0&&controlIndex<controls.size()&&inside(controls.get(controlIndex),formMain)&&!colorDots.isEmpty()){View current=controls.get(controlIndex);int adjacent=controlIndex+1;if(current.getParent() instanceof LinearLayout&&((LinearLayout)current.getParent()).getOrientation()==LinearLayout.HORIZONTAL&&adjacent<controls.size()&&controls.get(adjacent).getParent()==current.getParent()){focusControl(adjacent);return;}setupAccentReturn=controlIndex;focusControl(controls.indexOf(colorDots.get(0)));return;}
            if(page==Page.SETUP&&(setupStep==1||setupStep==3)&&controlIndex>=0&&controlIndex<controls.size()&&setupThemes.contains(controls.get(controlIndex))){ int index=setupThemes.indexOf(controls.get(controlIndex)),next=index; if(direction==-2){ if(index<2){ focusControl(0); return; } next-=2; } else if(direction==2){ if(index+2>=setupThemes.size()){ focusControl(controls.indexOf(setupThemes.get(setupThemes.size()-1))+1); return; } next+=2; } else if(direction==-1&&index%2==1) next--; else if(direction==1&&index%2==0) next++; focusControl(controls.indexOf(setupThemes.get(next))); return; }
            if(pickerActive()&&pickerSearch!=null&&pickerSearch.hasFocus()){ if(direction==2&&!pickerOptions.isEmpty()){ pickerSearch.clearFocus(); getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(pickerSearch.getWindowToken(),0); focusControl(controls.indexOf(pickerOptions.get(0))); } return; }
            if((page==Page.SETTINGS||page==Page.SETUP)&&controlIndex>=0&&controlIndex<controls.size()&&colorDots.contains(controls.get(controlIndex))){ colorColumns=((GridLayout)colorDots.get(0).getParent()).getColumnCount(); int index=colorDots.indexOf(controls.get(controlIndex)),next=index; if(direction==-1){ if(index%colorColumns==0){ focusControl(page==Page.SETUP?setupAccentReturn:1+settingsCategory); return; } next--; } else if(direction==1&&index%colorColumns<colorColumns-1) next++; else if(direction==-2) next-=colorColumns; else if(direction==2) next+=colorColumns; if(next<0) focusControl(controls.indexOf(colorDots.get(0))-1); else if(next<colorDots.size()) focusControl(controls.indexOf(colorDots.get(next)));else if(page==Page.SETUP&&direction==2)focusControl(controls.indexOf(setupNext));else if(page==Page.SETTINGS&&direction==2){int following=controls.indexOf(colorDots.get(colorDots.size()-1))+1;if(following<controls.size())focusControl(following);} return; }
            if(page==Page.SETTINGS&&controlIndex>=0&&controlIndex<controls.size()&&controls.get(controlIndex).getParent() instanceof OptionGrid){OptionGrid choices=(OptionGrid)controls.get(controlIndex).getParent();int index=choices.indexOfChild(controls.get(controlIndex)),columns=choices.getColumnCount(),next=index+(direction==1?1:direction==-1?-1:direction==2?columns:-columns);if(direction==-1&&index%columns==0){focusControl(1+settingsCategory);return;}if(direction==-2&&index<columns){focusControl(controls.indexOf((Button)choices.getChildAt(0))-1);return;}if(next>=0&&next<choices.getChildCount())focusControl(controls.indexOf((Button)choices.getChildAt(next)));else if(direction==2){int below=controls.indexOf((Button)choices.getChildAt(choices.getChildCount()-1))+1;if(below>0&&below<controls.size())focusControl(below);}return;}
            if(page==Page.SETTINGS&&landscape()&&!categories.isEmpty()){
                int first=controls.indexOf(categories.get(0)),last=first+categories.size()-1,content=last+1;
                if(controlIndex<first){ if(direction==2||direction==-1) focusControl(first+settingsCategory); return; }
                if(controlIndex<=last){
                    if(direction==1){ if(content<controls.size()) focusControl(content); return; }
                    if(direction==-1) return;
                    if(direction==-2&&controlIndex==first){ focusControl(0); return; }
                    int index=Math.max(first,Math.min(last,controlIndex+(direction<0?-1:1)));
                    settingsCategory=index-first; controlIndex=index; show(Page.SETTINGS); focusControl(index); return;
                }
                View parent=(View)controls.get(controlIndex).getParent(); boolean horizontal=parent instanceof LinearLayout&&((LinearLayout)parent).getOrientation()==LinearLayout.HORIZONTAL;
                if(direction==1||direction==-1){
                    int next=controlIndex+direction;
                    if(horizontal&&next>=content&&next<controls.size()&&controls.get(next).getParent()==parent) focusControl(next);
                    else if(direction==-1) focusControl(first+settingsCategory);
                    return;
                }
                int next=controlIndex+(direction<0?-1:1);
                while(horizontal&&next>=content&&next<controls.size()&&controls.get(next).getParent()==parent) next+=direction<0?-1:1;
                if(next<content) focusControl(0); else focusControl(Math.min(controls.size()-1,next)); return;
            }
            if(landscape()&&(direction==1||direction==-1)&&controlIndex>=0&&controlIndex<controls.size()&&formMain!=null&&formInfo!=null){
                View from=controls.get(controlIndex); boolean inMain=inside(from,formMain),inInfo=inside(from,formInfo); LinearLayout target=direction==1&&inMain?formInfo:direction==-1&&inInfo?formMain:null;
                if(target!=null){ View parent=(View)from.getParent(); int adjacent=controlIndex+direction; if(parent instanceof LinearLayout&&((LinearLayout)parent).getOrientation()==LinearLayout.HORIZONTAL&&adjacent>=0&&adjacent<controls.size()&&controls.get(adjacent).getParent()==parent){ focusControl(adjacent); return; }
                    int best=-1; float distance=Float.MAX_VALUE; int[] xy=new int[2]; from.getLocationOnScreen(xy); for(int i=0;i<controls.size();i++) if(inside(controls.get(i),target)&&controls.get(i).isEnabled()){ int[] to=new int[2]; controls.get(i).getLocationOnScreen(to); float d=Math.abs((xy[1]+from.getHeight()/2f)-(to[1]+controls.get(i).getHeight()/2f)); if(d<distance){distance=d;best=i;} } if(best>=0) focusControl(best); return;
                }
            }
            pageNavigate(direction<0?-1:1); return;
        }
        if(tools.isEmpty()) return;
        if(dockZone&&dock!=null){
            if(direction==-2){ boolean rightCorner=landscape()&&"thumb".equals(prefs().getString("dockStyle","thumb"))&&dock.items.size()>0&&dockIndex>=QuickAccess.leftCount(prefs(),dock.items.size()); dockZone=false; toolZone=rightCorner||cards.isEmpty(); if(rightCorner) toolIndex=tools.indexOf(ramButton); if("focus".equals(prefs().getString("dockBehavior","always"))) dock.expand(false); markSelection(); }
            else if(direction==1||direction==-1){ dockIndex=Math.max(0,Math.min(dock.items.size()-1,dockIndex+direction)); dock.focusItem(dockIndex); } return;
        }
        if(toolZone&&toolIndex==tools.indexOf(ramButton)){
            if(direction==-2){ toolIndex=tools.indexOf(findSettingsTool()); markSelection(); return; }
            if((direction==1||direction==2)&&dock!=null){ dockZone=true; toolZone=false; dockIndex="thumb".equals(prefs().getString("dockStyle","thumb"))?Math.min(Math.max(0,dock.items.size()-1),QuickAccess.leftCount(prefs(),dock.items.size())):Math.max(0,dock.items.size()-1); dock.expand(true); markSelection(); return; }
            if(direction==-1){ toolZone=cards.isEmpty(); if(toolZone) toolIndex=0; markSelection(); return; }
        }
        if(!toolZone&&direction==1&&((!"cards".equals(viewMode())||sections!=null&&sections.split)&&sections!=null&&selection.index()<cards.size()&&sections.rightEdge(selection.index()))&&landscape()){ toolZone=true; toolIndex=tools.indexOf(ramButton); markSelection(); return; }
        if(!toolZone&&direction==1&&selection.index()==cards.size()-1&&landscape()){ toolZone=true; toolIndex=tools.indexOf(ramButton); markSelection(); return; }
        if(direction==2&&dock!=null&&((!toolZone&&("cards".equals(viewMode())&&(sections==null||!sections.split)||sections==null||selection.index()>=cards.size()||sections.belowMissing(selection.index())))||(toolZone&&cards.isEmpty()))){ dockZone=true; toolZone=false; dockIndex=0; dock.expand(true); markSelection(); return; }
        if(cards.isEmpty()) toolZone=true; toolIndex=Math.max(0,Math.min(toolIndex,tools.size()-1));
        boolean dense=!"cards".equals(viewMode())||sections!=null&&sections.split;
        if(dense&&!toolZone&&!cards.isEmpty()&&sections!=null&&selection.index()<cards.size()){
            int index=selection.index(),target=direction==-2?sections.up(index):direction==2?sections.down(index):direction<0?sections.left(index):sections.right(index);
            if(direction==-2&&target<0){ toolZone=true; toolIndex=0; }
            else { if(direction==2&&target<0) target=sections.downFallback(index,cards.size()); if(target>=0) selection.move(target-index); markSelection(); return; }
        }
        if(direction==-2){ toolZone=true; toolIndex=0; if(!tools.isEmpty()) tools.get(toolIndex).requestFocus(); }
        else if(direction==2){ if(toolZone&&tools.get(toolIndex)==findSettingsTool()&&landscape()){ toolIndex=tools.indexOf(ramButton); toolZone=true; } else toolZone=cards.isEmpty(); }
        else if(toolZone){ int last=landscape()?tools.indexOf(findSettingsTool()):tools.size()-1; toolIndex=Math.max(0,Math.min(last,toolIndex+direction)); tools.get(toolIndex).requestFocus(); }
        else selection.move(direction);
        for(int i=0;i<tools.size();i++) tools.get(i).setActivated(controllerMode&&toolZone&&i==toolIndex);
        markSelection();
    }
    @Override public boolean onGenericMotionEvent(MotionEvent event){
        if(!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.onGenericMotionEvent(event);
        setInputMode(true);
        float x=event.getAxisValue(MotionEvent.AXIS_HAT_X),y=event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if(Math.abs(x)<.55f) x=event.getAxisValue(MotionEvent.AXIS_X); if(Math.abs(y)<.55f) y=event.getAxisValue(MotionEvent.AXIS_Y);
        int next=Math.abs(x)>=Math.abs(y)?x>.55f?1:x<-.55f?-1:0:y>.55f?2:y<-.55f?-2:0;
        if(next!=stickDirection){ stopStick(); stickDirection=next; if(next!=0){ navigate(next); main.postDelayed(repeat,360); } }
        return true;
    }
    private void stopStick(){ stickDirection=0; main.removeCallbacks(repeat); }
    @Override public void onWindowFocusChanged(boolean focused){ super.onWindowFocusChanged(focused); if(!focused) stopStick(); else focusedAt=SystemClock.uptimeMillis(); }
}
