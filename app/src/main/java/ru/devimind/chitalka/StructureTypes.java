package ru.devimind.chitalka;

import android.content.SharedPreferences;
import org.json.JSONArray;
import java.util.*;

/** User-defined structural names belong to the app, independently of book records. */
public final class StructureTypes {
    public static final String PREFERENCE="custom_structure_types";
    private static final List<String> DEFAULTS=Arrays.asList("Книга","Том","Часть","Раздел","Глава","Эпизод");
    private final SharedPreferences preferences;
    public StructureTypes(SharedPreferences prefs){preferences=prefs;}
    private static String clean(String value){return value==null?"":value.replaceAll("[\\s\\p{Z}]+"," ").trim();}
    private static String existing(List<String> values,String name){for(String value:values)if(value.equalsIgnoreCase(name))return value;return null;}
    public List<String> all(){
        List<String> values=new ArrayList<>(DEFAULTS);
        try{JSONArray custom=new JSONArray(preferences.getString(PREFERENCE,"[]"));for(int i=0;i<custom.length();i++){Object item=custom.opt(i);if(!(item instanceof String))continue;String name=clean((String)item);if(!name.isEmpty()&&existing(values,name)==null)values.add(name);}}catch(org.json.JSONException ignored){}
        return values;
    }
    public String remember(String value){
        String name=clean(value);if(name.isEmpty())throw new IllegalArgumentException("Введите название типа записи");
        List<String> values=all();String match=existing(values,name);if(match!=null)return match;
        JSONArray custom=new JSONArray();for(int i=DEFAULTS.size();i<values.size();i++)custom.put(values.get(i));custom.put(name);
        if(!preferences.edit().putString(PREFERENCE,custom.toString()).commit())throw new IllegalStateException("Не удалось сохранить тип записи");return name;
    }
}
