package org.taskdeck.app;

import android.content.SharedPreferences;
import java.util.*;

/** Printed-label profiles and conflict-swapping mappings, following PadBoard's convention. */
public final class ControllerBindings {
    public static final String[] ACTIONS={"open","exit","close","clear","others","options","move","swap"};
    public static final int[] DEFAULTS={96,97,99,100,103,109,102,104};
    public static final String[] NAMES={"Open app","Exit menu","Close app","Close all","Close all but current","App options","Move to other screen","Swap screens"};
    /** Actions that only exist with two screens; hidden from mapping elsewhere. */
    public static final Set<String> DUAL_SCREEN=Set.of("move","swap");
    public static final List<Integer> BUTTONS=List.of(96,97,99,100,102,103,104,105,106,107,109);
    public static final String[] PAGE_ACTIONS={"page_previous","page_next"};
    public static boolean paging(String action){ return Arrays.asList(PAGE_ACTIONS).contains(action); }
    private ControllerBindings(){}
    public static void reserveStart(SharedPreferences p){Map<String,Integer> values=read(p);Set<Integer> used=new HashSet<>(values.values());used.remove(108);boolean changed=false;for(int i=0;i<ACTIONS.length;i++)if(values.get(ACTIONS[i])==108){int fallback=p.getBoolean("swapped",false)?swapped(DEFAULTS[i]):DEFAULTS[i];if(used.contains(fallback))for(int candidate:BUTTONS)if(!used.contains(candidate)){fallback=candidate;break;}values.put(ACTIONS[i],fallback);used.add(fallback);changed=true;}if(changed)save(p,values);for(String action:PAGE_ACTIONS)if(p.getInt("map_"+action,0)==108){String other=action.equals("page_previous")?"page_next":"page_previous";int fallback=action.equals("page_previous")?102:103;for(int candidate:BUTTONS)if(candidate!=code(p,"open")&&candidate!=code(p,"exit")&&candidate!=code(p,other)){fallback=candidate;break;}p.edit().putInt("map_"+action,fallback).apply();}}
    public static int swapped(int code){ switch(code){ case 96:return 97; case 97:return 96; case 99:return 100; case 100:return 99; default:return code; } }
    public static int confirm(SharedPreferences p){ return p.getBoolean("swapped",false)?97:96; }
    public static int back(SharedPreferences p){ return p.getBoolean("swapped",false)?96:97; }
    public static Map<String,Integer> read(SharedPreferences p){
        Map<String,Integer> result=new LinkedHashMap<>(); for(int i=0;i<ACTIONS.length;i++){ int base=p.getBoolean("swapped",false)?swapped(DEFAULTS[i]):DEFAULTS[i]; result.put(ACTIONS[i],p.getInt("map_"+ACTIONS[i],base)); }
        // Dual-screen actions arrived later: an unsaved default yields to buttons the user already mapped.
        Set<Integer> used=new HashSet<>(); for(String action:ACTIONS) if(!DUAL_SCREEN.contains(action)||p.contains("map_"+action)) used.add(result.get(action));
        for(String action:ACTIONS) if(DUAL_SCREEN.contains(action)&&!p.contains("map_"+action)){ if(used.contains(result.get(action))) for(int candidate:BUTTONS) if(!used.contains(candidate)){ result.put(action,candidate); break; } used.add(result.get(action)); }
        return result;
    }
    public static int code(SharedPreferences p,String action){ return paging(action)?p.getInt("map_"+action,action.equals("page_previous")?102:103):read(p).get(action); }
    public static Map<String,Integer> assign(Map<String,Integer> original,String action,int code){
        Map<String,Integer> result=new LinkedHashMap<>(original); int old=result.get(action);
        for(String candidate:ACTIONS) if(!candidate.equals(action)&&Objects.equals(result.get(candidate),code)){ result.put(candidate,old); break; }
        result.put(action,code); return result;
    }
    private static void save(SharedPreferences p,Map<String,Integer> values){ SharedPreferences.Editor edit=p.edit(); values.forEach((a,c)->edit.putInt("map_"+a,c)); edit.apply(); }
    public static void assign(SharedPreferences p,String action,int code){ if(!BUTTONS.contains(code)) return; if(paging(action)){ String other=action.equals("page_previous")?"page_next":"page_previous"; int old=code(p,action); SharedPreferences.Editor edit=p.edit(); if(code(p,other)==code) edit.putInt("map_"+other,old); edit.putInt("map_"+action,code).apply(); return; } save(p,assign(read(p),action,code)); }
    public static String profile(SharedPreferences p){ return (p.getBoolean("psLabels",false)?"playstation":"abxy")+(p.getBoolean("swapped",false)?"_swapped":""); }
    public static void selectProfile(SharedPreferences p,String profile){
        boolean swap=profile.endsWith("_swapped"); Map<String,Integer> values=read(p);
        if(swap!=p.getBoolean("swapped",false)){ values.replaceAll((a,c)->swapped(c)); SharedPreferences.Editor edit=p.edit(); for(String action:PAGE_ACTIONS) if(p.contains("map_"+action)) edit.putInt("map_"+action,swapped(code(p,action))); edit.apply(); }
        p.edit().putBoolean("swapped",swap).putBoolean("psLabels",profile.startsWith("playstation")).apply(); save(p,values);
    }
    public static void calibrate(SharedPreferences p,int received){
        boolean swap=received==97; String style=p.getBoolean("psLabels",false)?"playstation":"abxy"; selectProfile(p,style+(swap?"_swapped":""));
        Map<String,Integer> values=read(p); for(int i=0;i<4;i++) values=assign(values,ACTIONS[i],swap?swapped(DEFAULTS[i]):DEFAULTS[i]); save(p,values); p.edit().putBoolean("confirmCalibrated",true).apply();
    }
    public static void reset(SharedPreferences p){ SharedPreferences.Editor edit=p.edit(); for(String action:ACTIONS) edit.remove("map_"+action); for(String action:PAGE_ACTIONS) edit.remove("map_"+action); edit.apply(); }
    public static String label(SharedPreferences p,int code){
        return label(p.getBoolean("psLabels",false),p.getBoolean("swapped",false),code);
    }
    public static String label(boolean ps,boolean swap,int code){
        int printed=swap?swapped(code):code;
        switch(printed){ case 96:return ps?"Cross":"A"; case 97:return ps?"Circle":"B"; case 99:return ps?"Square":"X"; case 100:return ps?"Triangle":"Y"; case 102:return "L1"; case 103:return "R1"; case 104:return "L2"; case 105:return "R2"; case 106:return "L3"; case 107:return "R3"; case 108:return ps?"Options":"Start"; case 109:return ps?"Share":"Select"; default:return "Button "+code; }
    }
    public static String badge(SharedPreferences p,String action){ return label(p,code(p,action)); }
}
