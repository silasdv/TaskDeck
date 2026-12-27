package org.taskdeck.app;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=33)
public class DisplayResolverTest {
    private static final List<Integer> DUO=List.of(0,2);
    @Test public void singleScreenLeavesPlacementToAndroid(){
        for(String mode:List.of("top","bottom","last")) assertEquals(DisplayResolver.NONE,DisplayResolver.choose(List.of(0),mode,0,"main"));
        assertEquals(DisplayResolver.NONE,DisplayResolver.choose(List.of(),"bottom",DisplayResolver.NONE,"main"));
    }
    @Test public void mainDisplayIsOnTopByDefaultAndBottomIsTheDefaultLaunchScreen(){
        assertEquals(List.of(0,2),DisplayResolver.order(DUO,"main"));
        assertEquals(List.of(0,2),DisplayResolver.order(DUO,null));
        assertEquals(2,DisplayResolver.choose(DUO,"bottom",DisplayResolver.NONE,"main"));
        assertEquals(2,DisplayResolver.choose(DUO,null,DisplayResolver.NONE,null));
        assertEquals(0,DisplayResolver.choose(DUO,"top",2,"main"));
        assertEquals(4,DisplayResolver.choose(List.of(0,4,7),"bottom",DisplayResolver.NONE,"main"));
    }
    @Test public void secondaryOnTopSwapsTopAndBottom(){
        assertEquals(List.of(2,0),DisplayResolver.order(DUO,"secondary"));
        assertEquals(2,DisplayResolver.choose(DUO,"top",DisplayResolver.NONE,"secondary"));
        assertEquals(0,DisplayResolver.choose(DUO,"bottom",DisplayResolver.NONE,"secondary"));
        assertEquals(List.of(0),DisplayResolver.order(List.of(0),"secondary"));
    }
    @Test public void lastUsedFallsBackToBottomWhenThatScreenIsGone(){
        assertEquals(0,DisplayResolver.choose(DUO,"last",0,"main"));
        assertEquals(2,DisplayResolver.choose(DUO,"last",2,"main"));
        assertEquals(2,DisplayResolver.choose(DUO,"last",9,"main"));
        assertEquals(0,DisplayResolver.choose(DUO,"last",DisplayResolver.NONE,"secondary"));
    }
    @Test public void dockAppsFollowTaskDeckUnlessAScreenIsChosen(){
        assertEquals(DisplayResolver.NONE,DisplayResolver.dock(DUO,"same","main"));
        assertEquals(DisplayResolver.NONE,DisplayResolver.dock(DUO,null,"main"));
        assertEquals(0,DisplayResolver.dock(DUO,"top","main"));
        assertEquals(2,DisplayResolver.dock(DUO,"bottom","main"));
        assertEquals(0,DisplayResolver.dock(DUO,"bottom","secondary"));
        assertEquals(DisplayResolver.NONE,DisplayResolver.dock(List.of(0),"top","main"));
    }
    @Test public void otherScreenIsTheTopOrBottomScreenTaskDeckIsNotOn(){
        assertEquals(0,DisplayResolver.other(DUO,2,"main"));
        assertEquals(2,DisplayResolver.other(DUO,0,"secondary"));
        assertEquals(DisplayResolver.NONE,DisplayResolver.other(List.of(0,4,7),7,"main"));
        assertEquals(DisplayResolver.NONE,DisplayResolver.other(List.of(0),0,"main"));
    }
    private static JSONObject task(int id,int display,boolean running) throws JSONException { return new JSONObject().put("id",id).put("displayId",display).put("running",running); }
    @Test public void stoppedTasksReopenOnTheirLastScreenUntilTheyAreClosed() throws Exception {
        JSONObject seen=DisplayResolver.rememberTasks(new JSONObject(),List.of(task(5,2,true),task(6,0,true),task(7,-1,false)),DUO);
        assertEquals("{\"5\":2,\"6\":0}",seen.toString());
        // Android stops task 5: it keeps its last screen while it stays in recents.
        JSONObject stopped=DisplayResolver.rememberTasks(seen,List.of(task(5,-1,false),task(6,0,true)),DUO);
        assertEquals(2,DisplayResolver.reopen(stopped,task(5,-1,false),DUO));
        assertEquals(DisplayResolver.NONE,DisplayResolver.reopen(stopped,task(6,0,true),DUO));
        assertEquals(DisplayResolver.NONE,DisplayResolver.reopen(stopped,task(7,-1,false),DUO));
        // Closing removes the task from recents, so its screen is forgotten.
        JSONObject closed=DisplayResolver.rememberTasks(stopped,List.of(task(6,0,true)),DUO);
        assertFalse(closed.has("5"));
        assertEquals(DisplayResolver.NONE,DisplayResolver.reopen(stopped,task(5,-1,false),List.of(0)));
        assertEquals(DisplayResolver.NONE,DisplayResolver.reopen(stopped,task(5,-1,false),List.of(0,4)));
    }
    @Test public void onlyBuiltInScreensCountUnlessExternalDisplaysAreAllowed(){
        assertTrue(DisplayResolver.counts(0,false,false));
        assertTrue(DisplayResolver.counts(2,true,false));
        assertFalse(DisplayResolver.counts(2,false,false));
        assertTrue(DisplayResolver.counts(2,false,true));
    }
    @Test public void screenSettingsAreBackedUpAndValidated() throws Exception {
        JSONObject settings=new JSONObject().put("launchScreen","top").put("topDisplay","secondary").put("dockScreen","bottom").put("externalScreen",true);
        String document=new JSONObject().put("format","TaskDeck settings").put("version",1).put("settings",settings).toString();
        JSONObject clean=SettingsBackup.validate(document);
        assertEquals("top",clean.getString("launchScreen")); assertEquals("secondary",clean.getString("topDisplay")); assertTrue(clean.getBoolean("externalScreen"));
        for(String[] bad:new String[][]{{"launchScreen","main"},{"topDisplay","bottom"},{"dockScreen","last"},{"coveredScreen","suspend"},{"suspendOnOpen","true"}}){
            JSONObject values=new JSONObject().put(bad[0],bad[1]);
            String invalid=new JSONObject().put("format","TaskDeck settings").put("version",1).put("settings",values).toString();
            assertThrows(JSONException.class,()->SettingsBackup.validate(invalid));
        }
    }
}
