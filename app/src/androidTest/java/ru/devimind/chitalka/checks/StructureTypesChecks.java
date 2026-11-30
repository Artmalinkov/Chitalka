package ru.devimind.chitalka.checks;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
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

/** Two phases verify real process/reinstall persistence; fixtures and preferences are restored. */
public final class StructureTypesChecks extends Instrumentation {
    private Activity activity;private Library library;private SharedPreferences prefs;private StructureTypes types;private File folder;
    private boolean restart,hadOriginal,loadedOriginal;private String original;private final List<String> own=new ArrayList<>();private final JSONArray checks=new JSONArray();
    private static final String[] DEFAULTS={"Книга","Том","Часть","Раздел","Глава","Эпизод"};
    @Override public void onCreate(Bundle args){super.onCreate(args);restart=args!=null&&"true".equals(args.getString("verifyRestart"));start();}
    private void expect(boolean value,String message){if(!value)throw new AssertionError(message);}
    private void pass(String message){checks.put(message);Bundle r=new Bundle();r.putString("check",message);sendStatus(0,r);}
    private AccessibilityNodeInfo find(AccessibilityNodeInfo node,String value){if(node==null)return null;if(value.equalsIgnoreCase(String.valueOf(node.getText()))||value.equals(String.valueOf(node.getContentDescription()))||value.equals(node.getViewIdResourceName()))return node;if("android.webkit.WebView".contentEquals(node.getClassName()))return null;for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo n=find(node.getChild(i),value);if(n!=null)return n;}return null;}
    private void tap(String value){for(int i=0;i<60;i++){AccessibilityNodeInfo n=find(getUiAutomation().getRootInActiveWindow(),value);while(n!=null&&!n.isClickable())n=n.getParent();if(n!=null&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){SystemClock.sleep(180);return;}SystemClock.sleep(100);}throw new AssertionError("Missing control: "+value);}
    private void input(int id,String value){runOnMainSync(()->((EditText)activity.findViewById(id)).setText(value));}
    private void customInput(String value){AccessibilityNodeInfo n=find(getUiAutomation().getRootInActiveWindow(),"ru.devimind.chitalka:id/custom_structure_type");expect(n!=null,"Custom type field");Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);expect(n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b),"Custom type input");}
    private void invoke(String name,String id)throws Exception{Method m=MainActivity.class.getDeclaredMethod(name,String.class);m.setAccessible(true);runOnMainSync(()->{try{m.invoke(activity,id);}catch(Exception e){throw new RuntimeException(e);}});SystemClock.sleep(300);}
    private void invoke(String name)throws Exception{Method m=MainActivity.class.getDeclaredMethod(name);m.setAccessible(true);runOnMainSync(()->{try{m.invoke(activity);}catch(Exception e){throw new RuntimeException(e);}});SystemClock.sleep(250);}
    private void editor(Library.Note note)throws Exception{Method m=MainActivity.class.getDeclaredMethod("openEditor",Library.Note.class);m.setAccessible(true);Library.Note current=library.note(note.id);runOnMainSync(()->{try{m.invoke(activity,current);}catch(Exception e){throw new RuntimeException(e);}});SystemClock.sleep(200);}
    private String paper(){String id=library.addPaper();own.add(id);Library.BookRow row=library.book(id);row.title="Типы записей — проверка "+own.size();library.saveBook(row);return id;}
    private void startActivity(){AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;getUiAutomation().setServiceInfo(info);activity=startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));runOnMainSync(()->activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));}
    private void open(String book)throws Exception{invoke("showBookDetails",book);if(!library.book(book).archived){tap("ru.devimind.chitalka:id/read_book");for(int i=0;i<100;i++){Field f=MainActivity.class.getDeclaredField("loading");f.setAccessible(true);if(!f.getBoolean(activity))break;SystemClock.sleep(100);}invoke("showPane");}tap("Записи");}
    private Library.Note saved(String book,String title){for(Library.Note n:library.notes(book))if(n.title.equals(title))return n;throw new AssertionError("Missing saved note: "+title);}
    private Library.Note add(String book,String type,String title){tap("+  Добавить");tap(type);input(R.id.note_title,title);input(R.id.note_body,"Описание записи "+title);tap("Готово");return saved(book,title);}
    private void shot(String name)throws Exception{SystemClock.sleep(300);Bitmap b=getUiAutomation().takeScreenshot();try(OutputStream out=new FileOutputStream(new File(folder,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    private void allChecks()throws Exception{
        hadOriginal=prefs.contains(StructureTypes.PREFERENCE);original=prefs.getString(StructureTypes.PREFERENCE,"[]");loadedOriginal=true;prefs.edit().remove(StructureTypes.PREFERENCE).commit();
        expect(types.all().equals(Arrays.asList(DEFAULTS)),"Exactly six default types in requested order");String first=paper(),existingBook=paper();startActivity();open(first);
        tap("+  Добавить");for(String name:DEFAULTS)expect(find(getUiAutomation().getRootInActiveWindow(),name)!=null,"Preset available: "+name);expect(find(getUiAutomation().getRootInActiveWindow(),"Свой вариант")!=null,"Custom option");shot("preset-types");tap("Отмена");expect(library.notes(first).isEmpty(),"Cancel creates no note");
        List<Library.Note> notes=new ArrayList<>();for(int i=0;i<DEFAULTS.length;i++){Library.Note n=add(first,DEFAULTS[i],(i+1)+". Проверка");expect(n.structureType.equals(DEFAULTS[i]),"Stored preset: "+DEFAULTS[i]);notes.add(n);}
        pass("Все шесть типов доступны в заданном порядке и сохраняются отдельно; отмена не создаёт запись");
        tap("+  Добавить");tap("Свой вариант");tap("Добавить");expect(find(getUiAutomation().getRootInActiveWindow(),"ru.devimind.chitalka:id/custom_structure_type")!=null&&types.all().size()==6,"Blank type rejected");customInput("  Сцена  ");tap("Добавить");input(R.id.note_title,"Первая сцена");shot("custom-type-editor");tap("Готово");Library.Note scene=saved(first,"Первая сцена");expect(scene.structureType.equals("Сцена")&&types.all().size()==7,"Custom name saved globally");
        tap("+  Добавить");tap("Свой вариант");customInput("сЦеНа");tap("Добавить");input(R.id.note_title,"Повторный выбор сцены");tap("Готово");expect(types.all().size()==7&&saved(first,"Повторный выбор сцены").structureType.equals("Сцена"),"Type deduplicated case-insensitively");
        int count=library.notes(first).size();tap("+  Добавить");tap("Свой вариант");customInput("Отменённый тип");tap("Отмена");expect(library.notes(first).size()==count&&!types.all().contains("Отменённый тип"),"Custom cancel leaves records and registry unchanged");
        pass("Свой вариант сохраняется один раз; пробелы нормализуются, регистр не создаёт дубликат, пустой ввод и отмена безопасны");
        Library.Note chapter=notes.get(4),section=notes.get(3);editor(chapter);tap("ru.devimind.chitalka:id/choose_structure_type");tap("Эпизод");expect(library.note(chapter.id).structureType.equals("Эпизод")&&library.note(chapter.id).body.equals(chapter.body),"Changing type preserves body");tap("ru.devimind.chitalka:id/choose_structure_type");tap("Глава");tap("Раздел: общие записи");tap(section.label());tap("Готово");expect(library.note(chapter.id).parent.equals(section.id)&&library.note(chapter.id).structureType.equals("Глава"),"Chapter nested in section");
        String md=library.markdown(first,library.load(first));expect(md.contains("### "+section.label())&&md.contains("#### "+chapter.label())&&md.contains("### Эпизод 6. Проверка")&&md.contains("### Книга 1. Проверка"),"Markdown retains types and nesting");
        pass("Тип меняется из редактора, Глава и Эпизод различаются; вложенность, содержимое и названия в Markdown сохраняются");
        open(existingBook);add(existingBook,"Сцена","Сцена в другой книге");expect(saved(existingBook,"Сцена в другой книге").structureType.equals("Сцена"),"Custom option in a previously created book");
        String future=paper();open(future);Library.Note manual=add(future,"Раздел","Ручной тип");editor(manual);input(R.id.structure_type,"Межглавие");tap("Готово");expect(types.all().contains("Межглавие"),"Free type editor also remembers explicit Done");tap("+  Добавить");expect(find(getUiAutomation().getRootInActiveWindow(),"Сцена")!=null&&find(getUiAutomation().getRootInActiveWindow(),"Межглавие")!=null,"Custom types offered in future book");shot("saved-custom-types");tap("Отмена");
        pass("Сохранённый тип доступен в уже существующих и новых книгах; ручной ввод типа по «Готово» также запоминается");
        ActivityMonitor monitor=addMonitor(MainActivity.class.getName(),null,false);runOnMainSync(activity::recreate);Activity restored=waitForMonitorWithTimeout(monitor,5000);removeMonitor(monitor);expect(restored!=null,"Activity recreated");activity=restored;for(int i=0;i<100&&activity.findViewById(R.id.notebook_entries)==null;i++)SystemClock.sleep(100);tap("+  Добавить");tap("Сцена");input(R.id.note_title,"После пересоздания");tap("Готово");expect(saved(future,"После пересоздания").structureType.equals("Сцена"),"Custom type survives activity recreation");library.deleteBook(first,true);expect(types.all().contains("Сцена"),"Deleting original book retains global type");
        pass("Тип сохраняется при пересоздании экрана и после удаления книги, в которой он впервые создан");
        File fb2=new File(folder,"types.fb2");try(Writer out=new OutputStreamWriter(new FileOutputStream(fb2),"UTF-8")){out.write("<FictionBook xmlns='http://www.gribuser.ru/xml/fictionbook/2.0'><description><title-info><book-title>Типы FB2 "+UUID.randomUUID()+"</book-title></title-info></description><body><section><title><p>Глава источника</p></title><p>Текст для проверки конспекта.</p></section></body></FictionBook>");}String fb=library.importBook(Uri.fromFile(fb2));own.add(fb);open(fb);expect(add(fb,"Эпизод","Эпизод FB2").structureType.equals("Эпизод"),"FB2 supports requested types");
        File pdf=new File(folder,"types.pdf");PdfDocument document=new PdfDocument();try{PdfDocument.Page page=document.startPage(new PdfDocument.PageInfo.Builder(600,800,1).create());Paint paint=new Paint();paint.setTextSize(24);page.getCanvas().drawText("Notebook types "+UUID.randomUUID(),40,60,paint);document.finishPage(page);try(OutputStream out=new FileOutputStream(pdf)){document.writeTo(out);}}finally{document.close();}String p=library.importBook(Uri.fromFile(pdf));own.add(p);open(p);expect(add(p,"Сцена","Сцена PDF").structureType.equals("Сцена"),"PDF supports shared custom types");
        pass("Готовые и общие пользовательские типы работают в конспектах FB2 и PDF");
        library.deleteBook(existingBook,false);open(existingBook);Library.Note retained=add(existingBook,"Том","Том в сохранённом конспекте");expect(retained.structureType.equals("Том")&&library.markdown(existingBook,library.load(existingBook)).contains("Сцена Сцена в другой книге"),"Saved notebook keeps old and new types");
        tap("Герои");tap("+  Добавить");tap("Герой");input(R.id.note_title,"Проверочный герой");tap("Готово");tap("Мои мысли");tap("+  Моя мысль");input(R.id.note_body,"Мысль не стала структурой");tap("Готово");expect(library.notes(existingBook).stream().anyMatch(n->n.type.equals("hero"))&&library.notes(existingBook).stream().anyMatch(n->n.type.equals("thought")),"Other tabs retain note kinds");
        pass("Типы доступны в сохранённых конспектах; добавление героев и мыслей сохраняет прежнее поведение");
        JSONObject state=new JSONObject().put("hadOriginal",hadOriginal).put("original",original).put("expected","Сцена").put("manual","Межглавие");write(new File(folder,"restart.json"),state);pass("Состояние для отдельного испытания перезапуска процесса сохранено на диск");
    }
    private void afterRestart()throws Exception{
        JSONObject state=new JSONObject(Library.read(new FileInputStream(new File(folder,"restart.json"))));hadOriginal=state.getBoolean("hadOriginal");original=state.getString("original");loadedOriginal=true;
        expect(types.all().contains(state.getString("expected"))&&types.all().contains(state.getString("manual")),"Custom types survive process death and APK update");String future=paper();startActivity();open(future);add(future,"Сцена","После перезапуска процесса");expect(saved(future,"После перезапуска процесса").structureType.equals("Сцена"),"Custom type usable in book created after process restart");pass("После остановки процесса и повторной установки APK сохранённый тип доступен при создании записи в новой книге");
    }
    private void write(File file,JSONObject data)throws Exception{try(Writer out=new OutputStreamWriter(new FileOutputStream(file),"UTF-8")){out.write(data.toString(2));}}
    @Override public void onStart(){Bundle result=new Bundle();JSONObject report=new JSONObject();try{library=new Library(getTargetContext());prefs=getTargetContext().getSharedPreferences("settings",Context.MODE_PRIVATE);types=new StructureTypes(prefs);folder=new File(getTargetContext().getFilesDir(),"structure-types-0.1.13");folder.mkdirs();if(restart)afterRestart();else allChecks();report.put("result","PASS");result.putString("result","PASS: "+checks.length()+" groups");}catch(Throwable error){try{report.put("result","FAIL").put("error",error.toString());shot("failure");}catch(Exception ignored){}result.putString("result","FAIL: "+error);}
        finally{if(activity!=null){runOnMainSync(activity::finish);waitForIdleSync();SystemClock.sleep(650);}for(String id:own)try{library.deleteBook(id,true);prefs.edit().remove("anchor_"+id).commit();}catch(Exception ignored){}if(loadedOriginal&&(restart||!"PASS".equals(report.optString("result")))){SharedPreferences.Editor e=prefs.edit();if(hadOriginal)e.putString(StructureTypes.PREFERENCE,original);else e.remove(StructureTypes.PREFERENCE);e.commit();}}
        try{report.put("checks",checks);write(new File(folder,restart?"restart-checks.json":"checks.json"),report);}catch(Exception ignored){}
        finish("PASS".equals(report.optString("result"))?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
