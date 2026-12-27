package org.taskdeck.app;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=33)
public class ScreenSectionsTest {
    private static final List<Integer> MAIN_TOP=List.of(0,2),MAIN_BOTTOM=List.of(2,0);
    private JSONObject task(String name,int display) throws Exception { return new JSONObject().put("label",name).put("package","pkg."+name).put("displayId",display).put("running",display>=0); }
    private JSONObject group(String name,int... displays) throws Exception { JSONArray members=new JSONArray(); for(int d:displays) members.put(task(name,d)); return task(name,displays[0]).put("members",members); }
    private List<String> labels(List<JSONObject> tasks){ List<String> out=new ArrayList<>(); for(JSONObject t:tasks) out.add(t.optString("label")); return out; }

    @Test public void bothScreensAndUnknownDisplaysJoinTheMainDisplaySectionWithATag() throws Exception {
        List<JSONObject> sorted=List.of(task("Obtainium",2),task("Settings",-1),task("Game",0),group("Cocoon",0,2),task("Firefox",0),group("Notes",2,2),task("Virtual",9));
        List<JSONObject> arranged=ScreenSections.arrange(sorted,MAIN_TOP,0);
        assertEquals(List.of("Settings","Game","Cocoon","Firefox","Virtual","Obtainium","Notes"),labels(arranged));
        var layout=new ScreenSections(arranged,MAIN_TOP,0,3,true);
        assertEquals(2,layout.sections.size()); assertEquals(5,layout.sections.get(0).count); assertEquals(2,layout.sections.get(1).count);
        assertEquals("Both screens",ScreenSections.tag(group("Cocoon",0,2),MAIN_TOP));
        assertEquals("Not running",ScreenSections.tag(task("Settings",-1),MAIN_TOP));
        assertEquals("Other display",ScreenSections.tag(task("Virtual",9),MAIN_TOP));
        assertNull(ScreenSections.tag(task("Game",0),MAIN_TOP)); assertNull(ScreenSections.tag(group("Notes",2,2),MAIN_TOP));
    }
    @Test public void unsplitLayoutsCanTagEachAppWithItsScreen() throws Exception {
        assertEquals("Top screen",ScreenSections.tag(task("Game",0),MAIN_TOP,true)); assertEquals("Bottom screen",ScreenSections.tag(group("Notes",2,2),MAIN_TOP,true));
        assertEquals("Bottom screen",ScreenSections.tag(task("Game",0),List.of(2,0),true)); assertEquals("Top screen",ScreenSections.tag(task("Notes",2),List.of(2,0),true));
        // Other tags don't change, and positions are never added with a single screen.
        assertEquals("Both screens",ScreenSections.tag(group("Cocoon",0,2),MAIN_TOP,true)); assertEquals("Not running",ScreenSections.tag(task("Settings",-1),MAIN_TOP,true));
        assertEquals("Other display",ScreenSections.tag(task("Virtual",9),MAIN_TOP,true)); assertNull(ScreenSections.tag(task("Game",0),List.of(0),true));
    }
    @Test public void positionIsTheScreensARunningAppIsOn() throws Exception {
        assertEquals(ScreenGlyph.TOP,ScreenSections.position(task("Game",0),MAIN_TOP)); assertEquals(ScreenGlyph.BOTTOM,ScreenSections.position(task("Notes",2),MAIN_TOP));
        assertEquals(ScreenGlyph.TOP|ScreenGlyph.BOTTOM,ScreenSections.position(group("Cocoon",0,2),MAIN_TOP)); assertEquals(ScreenGlyph.TOP,ScreenSections.position(task("Notes",2),MAIN_BOTTOM));
        assertEquals(0,ScreenSections.position(task("Settings",-1).put("lastDisplayId",2),MAIN_TOP)); assertEquals(0,ScreenSections.position(task("Virtual",9),MAIN_TOP)); assertEquals(0,ScreenSections.position(task("Game",0),List.of(0)));
    }
    @Test public void groupByScreenPutsBothThenTopThenBottomKeepingTheSortInside() throws Exception {
        List<JSONObject> sorted=List.of(task("Files",2),task("Game",0),group("Cocoon",0,2),task("Virtual",9),task("LocalSend",-1).put("lastDisplayId",2),task("Firefox",0),task("Notes",2));
        assertEquals(List.of("Cocoon","Game","Firefox","Files","LocalSend","Notes","Virtual"),labels(ScreenSections.byScreen(sorted,MAIN_TOP)));
        assertEquals(List.of("Cocoon","Files","LocalSend","Notes","Game","Firefox","Virtual"),labels(ScreenSections.byScreen(sorted,MAIN_BOTTOM)));
        assertEquals(labels(sorted),labels(ScreenSections.byScreen(sorted,List.of(0))));
    }
    @Test public void stoppedAppsAreListedUnderTheScreenTheyWereLastOn() throws Exception {
        JSONObject localSend=task("LocalSend",-1).put("lastDisplayId",2),unknown=task("Settings",-1);
        assertEquals(2,ScreenSections.section(localSend,MAIN_TOP,0)); assertEquals(0,ScreenSections.section(unknown,MAIN_TOP,0));
        assertEquals("Not running",ScreenSections.tag(localSend,MAIN_TOP)); assertEquals("Not running",ScreenSections.tag(unknown,MAIN_TOP));
        assertEquals(List.of("Settings","Game","LocalSend"),labels(ScreenSections.arrange(List.of(localSend,unknown,task("Game",0)),MAIN_TOP,0)));
        // A running task's live display always wins over a remembered one.
        assertEquals(0,ScreenSections.section(task("Game",0).put("lastDisplayId",2),MAIN_TOP,0));
    }
    @Test public void onlyAppsRunningOnOneScreenCanMoveToTheOther() throws Exception {
        assertEquals(2,ScreenSections.moveTarget(task("Game",0),MAIN_TOP)); assertEquals(0,ScreenSections.moveTarget(task("Notes",2),MAIN_TOP));
        assertEquals(0,ScreenSections.moveTarget(group("Notes",2,2),MAIN_TOP)); assertEquals(2,ScreenSections.moveTarget(task("Game",0),MAIN_BOTTOM));
        assertEquals(-1,ScreenSections.moveTarget(group("Cocoon",0,2),MAIN_TOP)); assertEquals(-1,ScreenSections.moveTarget(task("Settings",-1),MAIN_TOP));
        assertEquals(-1,ScreenSections.moveTarget(task("LocalSend",-1).put("lastDisplayId",2),MAIN_TOP)); assertEquals(-1,ScreenSections.moveTarget(task("Virtual",9),MAIN_TOP));
        assertEquals(-1,ScreenSections.moveTarget(task("Cocoon",0).put("launcher",true).put("home",true),MAIN_TOP)); /* Settings has a HOME activity (FallbackHome) but isn't the HOME app */ assertEquals(2,ScreenSections.moveTarget(task("Settings",0).put("launcher",true),MAIN_TOP)); assertEquals(-1,ScreenSections.moveTarget(task("Game",0),List.of(0)));
    }
    @Test public void swipingTowardTheOtherSectionMovesTheCard() {
        // Stacked sections and Cards rows: the top screen is above, so up moves to the top screen.
        assertEquals(120f,ScreenSections.swipeToward(ScreenSections.Arrangement.STACKED,true,5,-120),0f);
        assertEquals(-120f,ScreenSections.swipeToward(ScreenSections.Arrangement.STACKED,false,5,-120),0f);
        assertEquals(80f,ScreenSections.swipeToward(ScreenSections.Arrangement.ROWS,false,-200,80),0f);
        // List columns: the top screen is the left column, so left moves to the top screen and vertical drags do nothing.
        assertEquals(90f,ScreenSections.swipeToward(ScreenSections.Arrangement.COLUMNS,true,-90,300),0f);
        assertEquals(90f,ScreenSections.swipeToward(ScreenSections.Arrangement.COLUMNS,false,90,-300),0f);
    }
    @Test public void eachScreenHasItsOwnCurrentApp() throws Exception {
        List<JSONObject> layered=List.of(task("Notes",2).put("layer",3),task("Game",0).put("layer",1),task("Older",0).put("layer",2),task("Files",2).put("layer",0),task("Stopped",-1));
        assertEquals("Game",ScreenSections.current(layered,0).optString("label")); assertEquals("Files",ScreenSections.current(layered,2).optString("label"));
        assertEquals(Set.of("pkg.Game","pkg.Files"),ScreenSections.currentPackages(layered,MAIN_TOP));
        // Unlike Swap, a launcher in front is the current app, as upstream marks HOME current.
        List<JSONObject> home=List.of(task("Cocoon",0).put("home",true).put("layer",0),task("Game",0).put("layer",1));
        assertEquals("Cocoon",ScreenSections.current(home,0).optString("label")); assertNull(ScreenSections.front(home,0));
        assertNull(ScreenSections.current(layered,9)); assertEquals(Set.of("pkg.Game"),ScreenSections.currentPackages(List.of(task("Game",0)),MAIN_TOP));
    }
    @Test public void aSuspendedAppStaysCurrentWhileHomeCoversIt() throws Exception {
        JSONObject game=task("Game",0).put("id",7).put("layer",1),home=task("Cocoon",0).put("home",true).put("layer",0),files=task("Files",2).put("id",9).put("layer",0);
        JSONObject saved=new JSONObject().put("id",7).put("package","pkg.Game").put("displayId",0);
        assertEquals("Game",ScreenSections.resumable(List.of(home,game,files),saved).optString("label"));
        assertEquals(Set.of("pkg.Game","pkg.Files"),ScreenSections.currentPackages(List.of(home,game,files),MAIN_TOP,saved));
        // Another app opened there, the game closed, or nothing suspended: the real front app is current.
        JSONObject notes=task("Notes",0).put("id",8).put("layer",0); game.put("layer",1);
        assertNull(ScreenSections.resumable(List.of(notes,game,files),saved));
        assertEquals(Set.of("pkg.Notes","pkg.Files"),ScreenSections.currentPackages(List.of(notes,game,files),MAIN_TOP,saved));
        assertNull(ScreenSections.resumable(List.of(home,files),saved)); assertNull(ScreenSections.resumable(List.of(home,game,files),null));
        assertEquals(Set.of("pkg.Cocoon","pkg.Files"),ScreenSections.currentPackages(List.of(home,game,files),MAIN_TOP,null));
    }
    @Test public void swapUsesTheMostRecentRunningAppOnEachScreen() throws Exception {
        List<JSONObject> recents=List.of(task("Stopped",-1),task("Game",0),task("Home",2).put("home",true),task("Notes",2),task("Older",0));
        assertEquals("Game",ScreenSections.front(recents,0).optString("label"));
        assertNull("home is in front on the bottom screen",ScreenSections.front(recents,2));
        assertEquals("Notes",ScreenSections.front(List.of(task("Notes",2),task("Home",2).put("home",true)),2).optString("label"));
        // Recents order can lag behind what is in front; the per-screen layer wins when known.
        List<JSONObject> layered=List.of(task("Notes",0).put("layer",2),task("Home",0).put("home",true).put("layer",0),task("Game",2).put("layer",1),task("Older",2).put("layer",3));
        assertNull(ScreenSections.front(layered,0)); assertEquals("Game",ScreenSections.front(layered,2).optString("label"));
        assertNull(ScreenSections.front(List.of(task("Home",2).put("launcher",true).put("home",true)),2)); assertEquals("Settings",ScreenSections.front(List.of(task("Settings",2).put("launcher",true)),2).optString("label"));
    }
    @Test public void topSectionFollowsTheTopScreenSetting() throws Exception {
        List<JSONObject> sorted=List.of(task("Game",0),task("Obtainium",2),group("Cocoon",0,2));
        assertEquals(List.of("Obtainium","Game","Cocoon"),labels(ScreenSections.arrange(sorted,MAIN_BOTTOM,0)));
        assertEquals(1,ScreenSections.sectionCount(List.of(task("A",0),group("B",0,2),task("C",-1)),MAIN_TOP,0));
        assertEquals(0,ScreenSections.sectionCount(List.of(),MAIN_TOP,0));
    }
    @Test public void dividerTakesItsOwnRowOnlyBetweenSections() throws Exception {
        List<JSONObject> tasks=ScreenSections.arrange(List.of(task("A",0),task("B",0),task("C",0),task("D",0),task("E",2)),MAIN_TOP,0);
        var layout=new ScreenSections(tasks,MAIN_TOP,0,3,true);
        assertEquals(-1,layout.sections.get(0).dividerRow); assertEquals(2,layout.sections.get(1).dividerRow);
        assertArrayEquals(new int[]{0,0,0,1,3},layout.gridRow);
        assertArrayEquals(new int[]{0,1,2,0,0},layout.col);
        assertEquals(3,layout.cardRows); assertEquals(4,layout.gridRows);
    }
    @Test public void withoutSplitNavigationMatchesThePlainGrid() throws Exception {
        List<JSONObject> tasks=new ArrayList<>(); for(int i=0;i<7;i++) tasks.add(task("T"+i,i%2==0?0:2));
        for(int columns=1;columns<=4;columns++){
            var layout=new ScreenSections(tasks,MAIN_TOP,0,columns,false); int n=tasks.size();
            assertEquals(1,layout.sections.size());
            for(int i=0;i<n;i++){
                assertEquals(i/columns,layout.gridRow[i]); assertEquals(i%columns,layout.col[i]);
                assertEquals(i<columns?-1:i-columns,layout.up(i));
                assertEquals(i+columns>=n,layout.belowMissing(i));
                if(i+columns<n) assertEquals(i+columns,layout.down(i));
                assertEquals(i%columns>0?i-1:-1,layout.left(i));
                assertEquals(i%columns<columns-1&&i+1<n?i+1:-1,layout.right(i));
                assertEquals(i%columns==columns-1,layout.rightEdge(i));
            }
        }
    }
    @Test public void downReachesAShorterNextSectionInsteadOfSkippingIt() throws Exception {
        List<JSONObject> tasks=ScreenSections.arrange(List.of(task("A",0),task("B",0),task("C",0),task("D",2)),MAIN_TOP,0);
        var layout=new ScreenSections(tasks,MAIN_TOP,0,3,true);
        assertFalse(layout.belowMissing(2)); assertEquals(3,layout.down(2));
        assertEquals(0,layout.up(3)); assertEquals(-1,layout.up(0));
        assertTrue(layout.belowMissing(3)); assertEquals(-1,layout.down(3));
    }
    @Test public void listColumnsPutTopOnTheLeftAndMoveSidewaysBetweenScreens() throws Exception {
        // top: A B C (0..2), bottom: D E (3..4)
        List<JSONObject> tasks=ScreenSections.arrange(List.of(task("A",0),task("D",2),task("B",0),task("E",2),task("C",0)),MAIN_TOP,0);
        var layout=new ScreenSections(tasks,MAIN_TOP,0,1,true,ScreenSections.Arrangement.COLUMNS);
        assertEquals(2,layout.columns); assertEquals(3,layout.cardRows);
        assertArrayEquals(new int[]{0,0,0,1,1},layout.col); assertArrayEquals(new int[]{0,1,2,0,1},layout.gridRow);
        assertEquals(-1,layout.up(0)); assertEquals(1,layout.down(0)); assertTrue(layout.belowMissing(2)); assertEquals(-1,layout.down(2));
        assertEquals(3,layout.right(0)); assertEquals(4,layout.right(2)); assertEquals(-1,layout.left(0));
        assertEquals(1,layout.left(4)); assertEquals(-1,layout.right(4)); assertTrue(layout.rightEdge(4)); assertFalse(layout.rightEdge(1));
        assertEquals(2,layout.downFallback(2,5));
    }
    @Test public void listColumnsKeepBottomOnTheRightWhenTopIsEmpty() throws Exception {
        List<JSONObject> tasks=ScreenSections.arrange(List.of(task("D",2),task("E",2)),MAIN_TOP,0);
        var layout=new ScreenSections(tasks,MAIN_TOP,0,1,true,ScreenSections.Arrangement.COLUMNS);
        assertArrayEquals(new int[]{1,1},layout.col); assertEquals(1,layout.slot(0));
        assertEquals(-1,layout.left(0)); assertTrue(layout.rightEdge(0));
    }
    @Test public void cardRowsPutEachScreenOnItsOwnRow() throws Exception {
        // top: A B C (0..2), bottom: D (3)
        List<JSONObject> tasks=ScreenSections.arrange(List.of(task("A",0),task("B",0),task("C",0),task("D",2)),MAIN_TOP,0);
        var layout=new ScreenSections(tasks,MAIN_TOP,0,1,true,ScreenSections.Arrangement.ROWS);
        assertEquals(2,layout.cardRows); assertArrayEquals(new int[]{0,1,2,0},layout.col); assertEquals(1,layout.slot(3));
        assertEquals(1,layout.right(0)); assertEquals(-1,layout.right(2)); assertTrue(layout.rightEdge(2));
        assertEquals(3,layout.down(2)); assertFalse(layout.belowMissing(2)); assertTrue(layout.belowMissing(3));
        assertEquals(0,layout.up(3)); assertEquals(-1,layout.up(1));
        assertEquals(3,layout.downFallback(3,4));
        assertEquals(-1,layout.sections.get(1).dividerRow);
    }
    @Test public void shortRowInsideOneSectionStillLeadsToTheDock() throws Exception {
        List<JSONObject> tasks=ScreenSections.arrange(List.of(task("A",0),task("B",0),task("C",0),task("D",0),task("E",2)),MAIN_TOP,0);
        var layout=new ScreenSections(tasks,MAIN_TOP,0,3,true);
        assertTrue(layout.belowMissing(2)); assertEquals(3,layout.down(2));
        assertFalse(layout.belowMissing(3)); assertEquals(4,layout.down(3));
    }
}
