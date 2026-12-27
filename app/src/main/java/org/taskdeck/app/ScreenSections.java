package org.taskdeck.app;

import org.json.*;
import java.util.*;

/**
 * Splits task cards into a top-screen and a bottom-screen section and works out card positions and controller moves.
 * Cards that are on both screens, or on no known screen, go with the main display and carry a tag.
 * Arrangements: STACKED (Fit/Grid: sections one after another, with a divider row between them),
 * COLUMNS (List: top screen in the left column, bottom screen in the right) and
 * ROWS (Cards: top screen in the upper row, bottom screen in the lower row; each row scrolls on its own).
 */
final class ScreenSections {
    enum Arrangement { STACKED, COLUMNS, ROWS }
    static final class Section {
        /** slot: 0 for the top screen, 1 for the bottom screen (the column in COLUMNS, the row in ROWS). */
        final int display,slot,start,count,dividerRow;
        Section(int display,int slot,int start,int count,int dividerRow){ this.display=display; this.slot=slot; this.start=start; this.count=count; this.dividerRow=dividerRow; }
    }
    final List<Section> sections=new ArrayList<>();
    final boolean split; final Arrangement arrangement; final int columns,gridRows,cardRows;
    /** STACKED: grid row/column. COLUMNS: gridRow is the position in the column, col is the slot. ROWS: col is the position in the row. */
    final int[] gridRow,cardRow,col;
    private final int[] sectionOf;
    private final List<int[]> rows=new ArrayList<>(); // STACKED/ROWS card rows: {first index, count, section}

    private static Set<Integer> displays(JSONObject task){
        Set<Integer> result=new LinkedHashSet<>(); JSONArray members=task.optJSONArray("members");
        if(members==null) result.add(display(task)); else for(int i=0;i<members.length();i++){ JSONObject member=members.optJSONObject(i); if(member!=null) result.add(display(member)); }
        return result;
    }
    /** A stopped task has no display; use the screen TaskDeck last saw it on (lastDisplayId) when known. */
    private static int display(JSONObject task){
        int display=task.optInt("displayId",-1);
        return display<0&&!task.optBoolean("running",true)?task.optInt("lastDisplayId",-1):display;
    }
    private static boolean running(JSONObject task){
        JSONArray members=task.optJSONArray("members"); if(members==null) return task.optBoolean("running",true);
        for(int i=0;i<members.length();i++){ JSONObject member=members.optJSONObject(i); if(member!=null&&member.optBoolean("running",true)) return true; }
        return false;
    }
    /** Section display: the task's screen when it is on exactly one of {top, bottom}, otherwise the main display. */
    static int section(JSONObject task,List<Integer> order,int main){
        Set<Integer> known=displays(task); known.retainAll(order);
        return known.size()==1?known.iterator().next():main;
    }
    /** Card tag, or null: a stopped app, or why a card sits in the main display's section without being only there. */
    static String tag(JSONObject task,List<Integer> order){ return tag(task,order,false); }
    /** With {@code positions} (apps not split by screen, "Screen tags" on), an app on one screen is also tagged with that screen. */
    static String tag(JSONObject task,List<Integer> order,boolean positions){
        if(!running(task)) return "Not running";
        Set<Integer> known=displays(task); known.retainAll(order);
        if(known.size()>1) return "Both screens";
        if(!known.isEmpty()) return positions&&order.size()>1?(known.contains(order.get(0))?"Top screen":"Bottom screen"):null;
        return "Other display";
    }
    /** Screens a running app is on, as ScreenGlyph TOP/BOTTOM bits of {top, bottom}; 0 when stopped or on neither. */
    static int position(JSONObject task,List<Integer> order){
        if(order.size()<2 || !running(task)) return 0;
        Set<Integer> known=displays(task); return (known.contains(order.get(0))?ScreenGlyph.TOP:0)|(known.contains(order.get(1))?ScreenGlyph.BOTTOM:0);
    }
    /**
     * Screen a card can move to: the other of {top, bottom} when every window is running on one of them; -1 otherwise (stopped, both screens,
     * unknown display, the HOME app). Only the actual HOME app is excluded: "launcher" also covers apps with any HOME activity, such as Settings (FallbackHome).
     */
    static int moveTarget(JSONObject task,List<Integer> order){
        if(order.size()<2 || task.optBoolean("home") || tag(task,order)!=null) return -1;
        int here=section(task,order,order.get(0));
        return here==order.get(0)?order.get(1):order.get(0);
    }
    /** How far a card has been dragged toward the screen it would move to (negative: away). The top screen is above in STACKED and ROWS, and on the left in COLUMNS. */
    static float swipeToward(Arrangement arrangement,boolean towardTop,float dx,float dy){
        float along=arrangement==Arrangement.COLUMNS?dx:dy;
        return towardTop?-along:along;
    }
    /** Current app of a screen: its frontmost running task by layer (TaskDeck itself is never listed), else the most recent running one. Launchers count, as upstream marks HOME current. */
    static JSONObject current(List<JSONObject> tasks,int display){
        JSONObject front=null;
        for(JSONObject task:tasks){
            if(!task.optBoolean("running") || task.optInt("displayId",-1)!=display) continue;
            int layer=task.optInt("layer",-1);
            if(front==null || layer>=0 && (front.optInt("layer",-1)<0 || layer<front.optInt("layer",-1))) front=task;
        }
        return front;
    }
    /** Packages of the current app on each of the given screens. */
    static Set<String> currentPackages(List<JSONObject> tasks,List<Integer> order){
        Set<String> result=new HashSet<>();
        for(int display:order){ JSONObject task=current(tasks,display); if(task!=null) result.add(task.optString("package")); }
        return result;
    }
    /** Like currentPackages, but an app TaskDeck suspended to be seen (see resumable) stays current on its screen. */
    static Set<String> currentPackages(List<JSONObject> tasks,List<Integer> order,JSONObject suspended){
        JSONObject kept=resumable(tasks,suspended); Set<String> result=new HashSet<>();
        for(int display:order){ JSONObject task=kept!=null&&kept.optInt("displayId",-1)==display?kept:current(tasks,display); if(task!=null) result.add(task.optString("package")); }
        return result;
    }
    /** The app TaskDeck sent Home only so a dual-screen app wouldn't cover it, while HOME is still in front of it on its screen: it counts as current and Back returns to it. */
    static JSONObject resumable(List<JSONObject> tasks,JSONObject suspended){
        if(suspended==null) return null;
        for(JSONObject task:tasks) if(task.optInt("id")==suspended.optInt("id")&&task.optBoolean("running")){
            JSONObject front=current(tasks,task.optInt("displayId",-1));
            return front==null||front==task||front.optBoolean("home")?task:null;
        }
        return null;
    }
    /** Front app of a screen for Swap: its current app, or none when the HOME app is in front there (see moveTarget about launchers). */
    static JSONObject front(List<JSONObject> tasks,int display){
        JSONObject front=current(tasks,display);
        return front==null || front.optBoolean("home")?null:front;
    }
    /** Stable: top section first, keeping the user's sort order inside each section. */
    static List<JSONObject> arrange(List<JSONObject> tasks,List<Integer> order,int main){
        List<JSONObject> result=new ArrayList<>();
        for(int display:order) for(JSONObject task:tasks) if(section(task,order,main)==display) result.add(task);
        return result;
    }
    /** Unsplit "Group by screen": apps on both screens, then the top screen, then the bottom, then unknown; stable, so the chosen sort orders each group. Stopped apps use their remembered screen. */
    static List<JSONObject> byScreen(List<JSONObject> tasks,List<Integer> order){
        if(order.size()<2) return new ArrayList<>(tasks);
        List<JSONObject> result=new ArrayList<>(tasks);
        result.sort((a,b)->Integer.compare(screenRank(a,order),screenRank(b,order)));
        return result;
    }
    private static int screenRank(JSONObject task,List<Integer> order){
        Set<Integer> known=displays(task); boolean top=known.contains(order.get(0)),bottom=known.contains(order.get(1));
        return top&&bottom?0:top?1:bottom?2:3;
    }
    static int sectionCount(List<JSONObject> tasks,List<Integer> order,int main){
        Set<Integer> keys=new HashSet<>(); for(JSONObject task:tasks) keys.add(section(task,order,main)); return keys.size();
    }

    ScreenSections(List<JSONObject> tasks,List<Integer> order,int main,int columns,boolean split){ this(tasks,order,main,columns,split,Arrangement.STACKED); }
    /** Tasks must already be arranged. Without a split, everything is one STACKED section, matching a plain grid. */
    ScreenSections(List<JSONObject> tasks,List<Integer> order,int main,int columns,boolean split,Arrangement arrangement){
        this.split=split; this.arrangement=split?arrangement:Arrangement.STACKED; this.columns=this.arrangement==Arrangement.COLUMNS?2:Math.max(1,columns);
        int n=tasks.size(); gridRow=new int[n]; cardRow=new int[n]; col=new int[n]; sectionOf=new int[n];
        int grid=0,start=0,tallest=0;
        while(start<n){
            int display=split?section(tasks.get(start),order,main):main,end=start;
            while(end<n&&(!split||section(tasks.get(end),order,main)==display)) end++;
            int slot=split?Math.max(0,order.indexOf(display)):0;
            int dividerRow=this.arrangement==Arrangement.STACKED&&split&&!sections.isEmpty()?grid++:-1;
            sections.add(new Section(display,slot,start,end-start,dividerRow));
            for(int i=start;i<end;i++) sectionOf[i]=sections.size()-1;
            if(this.arrangement==Arrangement.COLUMNS){
                for(int i=start;i<end;i++){ gridRow[i]=i-start; cardRow[i]=i-start; col[i]=slot; }
                tallest=Math.max(tallest,end-start);
            } else {
                int width=this.arrangement==Arrangement.ROWS?Math.max(1,end-start):this.columns;
                for(int i=start;i<end;i+=width){
                    int count=Math.min(width,end-i);
                    for(int j=0;j<count;j++){ gridRow[i+j]=grid; cardRow[i+j]=rows.size(); col[i+j]=j; }
                    rows.add(new int[]{i,count,sections.size()-1}); grid++;
                }
            }
            start=end;
        }
        gridRows=this.arrangement==Arrangement.COLUMNS?tallest:grid; cardRows=this.arrangement==Arrangement.COLUMNS?tallest:rows.size();
    }

    /** 0 for a top-screen card, 1 for a bottom-screen card. */
    int slot(int i){ return sections.get(sectionOf[i]).slot; }
    private Section other(int i){ for(Section s:sections) if(s!=sections.get(sectionOf[i])) return s; return null; }
    private int position(int i){ return i-sections.get(sectionOf[i]).start; }

    int left(int i){
        if(arrangement==Arrangement.COLUMNS){ Section o=other(i); return col[i]==1&&o!=null&&o.slot==0?o.start+Math.min(position(i),o.count-1):-1; }
        return col[i]>0?i-1:-1;
    }
    int right(int i){
        if(arrangement==Arrangement.COLUMNS){ Section o=other(i); return col[i]==0&&o!=null&&o.slot==1?o.start+Math.min(position(i),o.count-1):-1; }
        int[] row=rows.get(cardRow[i]); return col[i]<row[1]-1?i+1:-1;
    }
    /** RIGHT from here leaves the cards (to the RAM panel in landscape). */
    boolean rightEdge(int i){ return arrangement==Arrangement.STACKED?col[i]==columns-1:right(i)<0; }
    /** -1 where UP leaves the cards (the toolbar is above). */
    int up(int i){
        if(arrangement==Arrangement.COLUMNS) return position(i)>0?i-1:-1;
        if(cardRow[i]==0) return -1; int[] row=rows.get(cardRow[i]-1); return row[0]+Math.min(col[i],row[1]-1);
    }
    /** True where DOWN leaves the cards for the Dock. In STACKED this matches a plain grid; a shorter row in the next section doesn't count, so no section is skipped. */
    boolean belowMissing(int i){
        if(arrangement==Arrangement.COLUMNS) return position(i)==sections.get(sectionOf[i]).count-1;
        if(cardRow[i]==cardRows-1) return true;
        int[] row=rows.get(cardRow[i]),next=rows.get(cardRow[i]+1);
        return next[2]==row[2]&&col[i]>=next[1];
    }
    /** -1 on the last row (or the end of a column). */
    int down(int i){
        if(arrangement==Arrangement.COLUMNS) return belowMissing(i)?-1:i+1;
        if(cardRow[i]==cardRows-1) return -1; int[] next=rows.get(cardRow[i]+1); return next[0]+Math.min(col[i],next[1]-1);
    }
    /** Where DOWN goes when nothing is below and there is no Dock: a plain grid jumps to the last card; split rows and columns stay put. */
    int downFallback(int i,int count){ return arrangement==Arrangement.STACKED?count-1:i; }
}
