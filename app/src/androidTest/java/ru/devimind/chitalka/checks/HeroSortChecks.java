package ru.devimind.chitalka.checks;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.widget.*;
import org.json.*;
import ru.devimind.chitalka.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/** Uses only its own books and restores the owner's sorting preferences. */
public final class HeroSortChecks extends Instrumentation {
    private Activity activity;private Library library;private File folder;private SharedPreferences prefs;
    private final List<String> own=new ArrayList<>();private final JSONArray checks=new JSONArray();
    private final Set<String> names=new HashSet<>(Arrays.asList("Яков","Анна","Борис","Вера"));
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void expect(boolean value,String message){if(!value)throw new AssertionError(message);}
    private void pass(String message){checks.put(message);Bundle b=new Bundle();b.putString("check",message);sendStatus(0,b);}
    private AccessibilityNodeInfo find(AccessibilityNodeInfo node,String value){if(node==null)return null;if(value.equalsIgnoreCase(String.valueOf(node.getText()))||value.equals(String.valueOf(node.getContentDescription()))||value.equals(node.getViewIdResourceName()))return node;for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo found=find(node.getChild(i),value);if(found!=null)return found;}return null;}
    private void tap(String value){for(int i=0;i<60;i++){AccessibilityNodeInfo node=find(getUiAutomation().getRootInActiveWindow(),value);if(node==null)for(android.view.accessibility.AccessibilityWindowInfo window:getUiAutomation().getWindows()){node=find(window.getRoot(),value);if(node!=null)break;}while(node!=null&&!node.isClickable())node=node.getParent();if(node!=null&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK)){SystemClock.sleep(220);return;}SystemClock.sleep(100);}throw new AssertionError("Missing control: "+value);}
    private void inputHeroName(String name){runOnMainSync(()->((EditText)activity.findViewById(R.id.note_title)).setText(name));}
    private String editorText(int id){java.util.concurrent.atomic.AtomicReference<String> value=new java.util.concurrent.atomic.AtomicReference<>();runOnMainSync(()->{TextView field=activity.findViewById(id);value.set(field==null?null:field.getText().toString());});return value.get();}
    private void invoke(String name,String id)throws Exception{Method m=MainActivity.class.getDeclaredMethod(name,String.class);m.setAccessible(true);runOnMainSync(()->{try{m.invoke(activity,id);}catch(Exception e){throw new RuntimeException(e);}});SystemClock.sleep(350);}
    private void refresh()throws Exception{Method m=MainActivity.class.getDeclaredMethod("showNoteList");m.setAccessible(true);runOnMainSync(()->{try{m.invoke(activity);}catch(Exception e){throw new RuntimeException(e);}});SystemClock.sleep(220);}
    private Library.Note hero(String book,String name,long date){Library.Note n=library.add(book,"hero",-1,"Описание "+name);n.title=name;library.save(n);ContentValues values=new ContentValues();values.put("created",date);library.getWritableDatabase().update("notes",values,"id=?",new String[]{n.id});return library.note(n.id);}
    private String paper(){String id=library.addPaper();own.add(id);return id;}
    private void order(String book,String field,boolean desc,String... expected){List<String> actual=new ArrayList<>();for(Library.Note n:library.heroes(book,field,desc))actual.add(n.title.trim());expect(actual.equals(Arrays.asList(expected)),field+"/"+desc+": "+actual);}
    private void collect(View v,List<String> actual){if(v instanceof TextView){String t=((TextView)v).getText().toString();if(names.contains(t))actual.add(t);}if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)collect(((ViewGroup)v).getChildAt(i),actual);}
    private void uiOrder(String... expected){List<String> actual=new ArrayList<>();runOnMainSync(()->{View entries=activity.findViewById(R.id.notebook_entries);expect(entries!=null,"Hero entries displayed");collect(entries,actual);});expect(actual.equals(Arrays.asList(expected)),"Displayed order: "+actual);}
    private void shot(String name)throws Exception{SystemClock.sleep(350);Bitmap b=getUiAutomation().takeScreenshot();try(OutputStream out=new FileOutputStream(new File(folder,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    private void checkSort()throws Exception{
        expect(library.getReadableDatabase().getVersion()==7,"Schema 7");SQLiteDatabase fresh=SQLiteDatabase.create(null);try{library.onConfigure(fresh);library.onCreate(fresh);try(Cursor c=fresh.rawQuery("SELECT created FROM notes",null)){expect(c.getColumnIndex("created")>=0,"Creation column on fresh database");}}finally{fresh.close();}
        SQLiteDatabase legacyDb=SQLiteDatabase.create(null);try{
            library.onConfigure(legacyDb);library.onCreate(legacyDb);legacyDb.execSQL("ALTER TABLE notes DROP COLUMN created");
            legacyDb.execSQL("INSERT INTO books(id,title,author,opened) VALUES('old-book','Старая книга','Автор',42)");
            legacyDb.execSQL("INSERT INTO notes(id,book_id,type,title,body,position,updated) VALUES('a','old-book','hero','Яков','Описание Якова',1,9999),('b','old-book','hero','Анна','Описание Анны',2,1111)");
            legacyDb.execSQL("INSERT INTO hero_relations(id,book_id,hero_a,hero_b,description,updated) VALUES('link','old-book','a','b','Друзья',55)");
            library.onUpgrade(legacyDb,5,6);
            try(Cursor c=legacyDb.rawQuery("SELECT title,body,position,updated,created FROM notes ORDER BY position",null)){expect(c.moveToFirst()&&c.getString(0).equals("Яков")&&c.getString(1).equals("Описание Якова")&&c.getInt(2)==1&&c.getInt(3)==9999&&c.getLong(4)==0,"First old hero retained without inventing a date");expect(c.moveToNext()&&c.getString(0).equals("Анна")&&c.getInt(2)==2&&c.getInt(3)==1111&&c.getLong(4)==0&&!c.moveToNext(),"Second old hero and insertion order retained");}
            try(Cursor c=legacyDb.rawQuery("SELECT description FROM hero_relations WHERE id='link'",null)){expect(c.moveToFirst()&&c.getString(0).equals("Друзья"),"Old relationship retained");}
            try(Cursor c=legacyDb.rawQuery("PRAGMA foreign_key_check",null)){expect(!c.moveToFirst(),"Foreign keys intact after migration");}
        }finally{legacyDb.close();}
        pass("Новая база и миграция 5 → 6 сохраняют прежних героев, описания, порядок и связь без выдуманных дат");
        String data=paper();Library.Note yakov=hero(data,"Яков",1000),anna=hero(data,"Анна",2000),boris=hero(data,"борис",3000),evgeny=hero(data,"Евгений",4000),yo=hero(data,"Ёж",5000),zhanna=hero(data,"Жанна",6000);
        library.add(data,"thought",-1,"Не герой");hero(paper(),"Другой конспект",7000);
        order(data,"name",false,"Анна","борис","Евгений","Ёж","Жанна","Яков");order(data,"name",true,"Яков","Жанна","Ёж","Евгений","борис","Анна");
        order(data,"added",true,"Жанна","Ёж","Евгений","борис","Анна","Яков");order(data,"added",false,"Яков","Анна","борис","Евгений","Ёж","Жанна");
        pass("Русский алфавит, Е/Ё, регистр и оба направления даты; чужие книги и другие типы исключены");
        long created=anna.created;anna.title="Анастасия";anna.body="Правка спустя время";anna.created=999999;library.save(anna);expect(library.note(anna.id).created==created,"Saving cannot change creation time");
        order(data,"added",false,"Яков","Анастасия","борис","Евгений","Ёж","Жанна");
        String ties=paper();Library.Note first=hero(ties," анна ",1000),second=hero(ties,"Анна",1000);expect(library.heroes(ties,"name",false).get(0).id.equals(first.id)&&library.heroes(ties,"name",true).get(0).id.equals(second.id),"Equal names and dates have stable insertion tie-breaker");
        String legacy=paper();hero(legacy,"Первый старый",0);hero(legacy,"Второй старый",0);hero(legacy,"Новый",1000);order(legacy,"added",true,"Новый","Второй старый","Первый старый");order(legacy,"added",false,"Первый старый","Второй старый","Новый");
        pass("Дата добавления неизменна при правке; одинаковые имена/даты и прежние записи имеют устойчивый порядок");
        String book=paper();Library.BookRow row=library.book(book);row.title="Сортировка героев — проверка";library.saveBook(row);hero(book,"Яков",1000);Library.Note originalAnna=hero(book,"Анна",2000),originalBoris=hero(book,"Борис",3000);
        Library.HeroRelation originalLink=library.connectHeroes(originalAnna.id,originalBoris.id,"Знакомые");
        Library.Note linkedQuote=library.add(book,"quote",-1,"Цитата Анны");
        library.linkQuoteHero(linkedQuote.id,originalAnna.id);
        hero(paper(),"Вера",1000);
        prefs.edit().remove("hero_sort").remove("hero_desc").commit();
        AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS|AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
        activity=startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));runOnMainSync(()->activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));invoke("showBookDetails",book);tap("ru.devimind.chitalka:id/read_book");tap("Конспект");tap("Герои");uiOrder("Борис","Анна","Яков");shot("newest-first");
        tap("ru.devimind.chitalka:id/hero_sort_direction");uiOrder("Яков","Анна","Борис");expect(!prefs.getBoolean("hero_desc",true),"Date ascending persisted");
        tap("ru.devimind.chitalka:id/hero_sort");tap("Отмена");uiOrder("Яков","Анна","Борис");
        pass("В интерфейсе по умолчанию новые сверху; переключение даты и отмена диалога работают");
        tap("ru.devimind.chitalka:id/hero_sort");tap("По алфавиту");uiOrder("Анна","Борис","Яков");tap("ru.devimind.chitalka:id/hero_sort_direction");uiOrder("Яков","Борис","Анна");shot("alphabet-descending");
        tap("ru.devimind.chitalka:id/hero_sort");tap("По алфавиту");uiOrder("Яков","Борис","Анна");
        tap("Яков");runOnMainSync(()->((EditText)activity.findViewById(R.id.note_body)).setText("Обновлённое описание"));tap("Назад к записям");uiOrder("Яков","Борис","Анна");
        pass("А → Я / Я → А, повторный выбор и возврат из редактора сохраняют выбранный порядок");
        ActivityMonitor monitor=addMonitor(MainActivity.class.getName(),null,false);runOnMainSync(activity::recreate);Activity restored=waitForMonitorWithTimeout(monitor,5000);removeMonitor(monitor);expect(restored!=null,"Activity recreated");activity=restored;
        for(int i=0;i<100&&activity.findViewById(R.id.hero_sort)==null;i++)SystemClock.sleep(100);uiOrder("Яков","Борис","Анна");
        runOnMainSync(activity::finish);activity=startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));invoke("showBookDetails",book);tap("ru.devimind.chitalka:id/read_book");tap("Конспект");tap("Герои");uiOrder("Яков","Борис","Анна");
        pass("Настройка сохраняется при пересоздании Activity и новом запуске приложения");
        int initialCount=library.heroes(book,"added",false).size();
        tap("+  Добавить");inputHeroName(" ан");tap("Анна");
        expect("Описание Анна".equals(editorText(R.id.note_body)),"Suggestion opens the existing hero editor");
        expect(library.heroes(book,"added",false).size()==initialCount,"Suggestion creates no duplicate");
        tap("Назад к записям");
        tap("+  Добавить");inputHeroName("  аННа  ");tap("Продолжить");
        expect("Анна".equals(editorText(R.id.note_title))&&"Описание Анна".equals(editorText(R.id.note_body)),"Typed name opens original hero regardless of case and spaces");
        runOnMainSync(()->((EditText)activity.findViewById(R.id.note_body)).setText("Дополненное описание Анны"));
        tap("Готово");
        expect(library.note(originalAnna.id).body.equals("Дополненное описание Анны")&&library.note(originalAnna.id).created==2000,"Edits go to the original ID with its original creation date");
        expect(library.heroRelation(originalLink.id)!=null&&library.note(linkedQuote.id).quoteHero.equals(originalAnna.id),"Relationship and quote reference remain on the original hero");
        tap("+  Добавить");inputHeroName("   ");tap("Продолжить");
        expect(editorText(R.id.note_body)==null,"Blank name stays in the name form");
        tap("Назад к записям");
        expect(library.heroes(book,"added",false).size()==initialCount,"No blank record or duplicate was created");
        pass("Подсказка и ручной ввод открывают исходную карточку с её связью и цитатой. Пустой ввод и отмена не создают карточку");
        tap("ru.devimind.chitalka:id/hero_sort");tap("По дате добавления");uiOrder("Борис","Анна","Яков");
        tap("+  Добавить");inputHeroName("Вера");tap("Продолжить");
        expect("Вера".equals(editorText(R.id.note_title))&&"".equals(editorText(R.id.note_body)),"An identical name in another book does not prevent creation");
        tap("Назад к записям");uiOrder("Вера","Борис","Анна","Яков");
        tap("Яков");runOnMainSync(()->((EditText)activity.findViewById(R.id.note_body)).setText("Ещё одна правка"));tap("Назад к записям");uiOrder("Вера","Борис","Анна","Яков");
        pass("Добавленный через интерфейс герой появляется сверху; правка старого героя не меняет дату");
        library.deleteBook(book,false);invoke("showBookDetails",book);tap("Герои");uiOrder("Вера","Борис","Анна","Яков");tap("ru.devimind.chitalka:id/hero_sort");tap("По алфавиту");uiOrder("Анна","Борис","Вера","Яков");
        tap("Мои мысли");expect(activity.findViewById(R.id.hero_sort)==null,"Sorting is confined to hero tab");tap("Герои");uiOrder("Анна","Борис","Вера","Яков");
        pass("Сортировка работает в сохранённом конспекте и не меняет другие вкладки");
        String empty=paper();invoke("showBookDetails",empty);tap("ru.devimind.chitalka:id/read_book");tap("Конспект");tap("Герои");uiOrder();tap("ru.devimind.chitalka:id/hero_sort_direction");uiOrder();shot("empty-heroes");
        pass("Пустой список поддерживает выбор сортировки без ошибки");
    }
    @Override public void onStart(){Bundle result=new Bundle();JSONObject report=new JSONObject();Map<String,?> original=null;try{library=new Library(getTargetContext());prefs=getTargetContext().getSharedPreferences("settings",Context.MODE_PRIVATE);original=new HashMap<>(prefs.getAll());folder=new File(getTargetContext().getFilesDir(),"hero-sort-0.1.12");folder.mkdirs();checkSort();report.put("result","PASS");result.putString("result","PASS: "+checks.length()+" groups");}catch(Throwable error){try{report.put("result","FAIL").put("error",error.toString());}catch(Exception ignored){}result.putString("result","FAIL: "+error);}
        finally{if(!"PASS".equals(report.optString("result")))try{shot("failure");}catch(Exception ignored){}if(activity!=null)runOnMainSync(activity::finish);for(String id:own)try{library.deleteBook(id,true);}catch(Exception ignored){}if(original!=null){SharedPreferences.Editor e=prefs.edit();for(String key:new String[]{"hero_sort","hero_desc"}){Object value=original.get(key);if(value instanceof String)e.putString(key,(String)value);else if(value instanceof Boolean)e.putBoolean(key,(Boolean)value);else e.remove(key);}e.commit();}}
        try{report.put("checks",checks);try(Writer out=new OutputStreamWriter(new FileOutputStream(new File(folder,"checks.json")),"UTF-8")){out.write(report.toString(2));}}catch(Exception ignored){}
        finish("PASS".equals(report.optString("result"))?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
