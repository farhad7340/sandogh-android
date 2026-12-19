package ir.sandogh.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private final int navy = Color.rgb(16,29,53), teal = Color.rgb(22,184,176), pale = Color.rgb(241,246,249), ink = Color.rgb(31,45,61);
    private DatabaseHelper db;
    private LinearLayout root, body;

    @Override public void onCreate(Bundle state) { super.onCreate(state); getWindow().setStatusBarColor(navy); getWindow().setNavigationBarColor(navy); db = new DatabaseHelper(this); showDashboard(); }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setGravity(Gravity.RIGHT); t.setTextDirection(View.TEXT_DIRECTION_RTL);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); t.setPadding(8,8,8,8); return t;
    }
    private Button button(String s, Runnable action) {
        Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE); b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(teal)); b.setOnClickListener(v -> action.run()); return b;
    }
    private void base(String title) {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(pale);
        TextView header = text("صندوق من | " + title, 21, Color.WHITE, true); header.setBackgroundColor(navy); header.setPadding(20,22,20,22); root.addView(header);
        ScrollView scroll = new ScrollView(this); body = new LinearLayout(this); body.setPadding(16,16,16,24); body.setOrientation(LinearLayout.VERTICAL); scroll.addView(body); root.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav = new LinearLayout(this); nav.setBackgroundColor(navy); nav.setGravity(Gravity.CENTER); nav.addView(button("داشبورد", this::showDashboard)); nav.addView(button("اعضا", this::showMembers)); nav.addView(button("عضو جدید", this::showAddMember)); root.addView(nav);
        setContentView(root);
    }
    private void card(String title, String value) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(16,14,16,14); c.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.WHITE)); c.setBackgroundColor(Color.WHITE);
        c.addView(text(title,14,ink,false)); c.addView(text(value,25,teal,true)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,0,0,12); body.addView(c,lp);
    }
    private void showDashboard() {
        base("داشبورد"); body.addView(text("خوش آمدید 👋",22,navy,true)); body.addView(text("نمای کلی صندوق",15,ink,false));
        card("اعضای فعال", String.valueOf(db.getMemberCount())); card("تسهیلات فعال", String.valueOf(db.getActiveLoanCount()));
        card("کارمزد پیش‌فرض", "۳٪ (قابل تنظیم در مرحله تنظیمات)");
        body.addView(text("نسخه آغازین",13,ink,true)); body.addView(text("اطلاعات اعضا روی همین گوشی ذخیره می‌شود. ثبت اعضا، تسهیلات و تراکنش‌ها در دسترس است.",14,ink,false));
        body.addView(button("＋ ثبت عضو جدید", this::showAddMember)); body.addView(button("مشاهده فهرست اعضا", this::showMembers));
        body.addView(button("ثبت تسهیلات", this::showLoan));
        body.addView(button("ثبت تراکنش", this::showTransaction));
        body.addView(button("فهرست تسهیلات", this::showLoans));
        body.addView(button("فهرست تراکنش‌ها", this::showTransactions));
    }
    private void showMembers() {
        base("مدیریت اعضا"); EditText search = new EditText(this); search.setSingleLine(true); search.setHint("جستجو با نام، کد ملی یا موبایل"); search.setTextDirection(View.TEXT_DIRECTION_RTL); body.addView(search);
        LinearLayout results = new LinearLayout(this); results.setOrientation(LinearLayout.VERTICAL); body.addView(results);
        Runnable refresh = () -> { results.removeAllViews(); try (Cursor c = db.getMembers(search.getText().toString())) { while(c.moveToNext()) {
            String nid = c.getString(1); String masked = nid.length()==10 ? nid.substring(0,3)+"****"+nid.substring(7) : nid;
            TextView item = text(c.getString(2)+" "+c.getString(3)+"\nکد عضویت: "+masked+"   |   "+(c.getString(4)==null?"":c.getString(4)),16,ink,true); item.setBackgroundColor(Color.WHITE); item.setPadding(16,18,16,18); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,8,0,8); results.addView(item,lp);
        } if(c.getCount()==0) results.addView(text("هنوز عضوی ثبت نشده است.",15,ink,false)); }};
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){} public void onTextChanged(CharSequence s,int st,int before,int count){refresh.run();} public void afterTextChanged(android.text.Editable e){}});
        body.addView(button("＋ افزودن عضو", this::showAddMember)); refresh.run();
    }
    private EditText field(String hint, int type) { EditText e = new EditText(this); e.setHint(hint); e.setInputType(type); e.setSingleLine(true); e.setTextDirection(View.TEXT_DIRECTION_RTL); body.addView(e); return e; }
    private void showAddMember() {
        base("ثبت عضو جدید"); body.addView(text("پرونده عضو",19,navy,true));
        EditText first=field("نام",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText last=field("نام خانوادگی",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText nid=field("کد ملی ۱۰ رقمی (شناسه یکتا)",InputType.TYPE_CLASS_NUMBER);
        EditText mobile=field("شماره موبایل",InputType.TYPE_CLASS_PHONE);
        EditText joined=field("تاریخ عضویت (مثلاً ۱۴۰۵/۰۹/۲۷)",InputType.TYPE_CLASS_TEXT);
        body.addView(button("ذخیره عضو", () -> {
            String f=first.getText().toString().trim(), l=last.getText().toString().trim(), n=toEnglishDigits(nid.getText().toString().trim()), m=mobile.getText().toString().trim(), j=joined.getText().toString().trim();
            if(f.isEmpty()||l.isEmpty()){toast("نام و نام خانوادگی را وارد کنید.");return;}
            if(!n.matches("[0-9]{10}")){toast("کد ملی باید دقیقاً ۱۰ رقم باشد.");return;}
            if(!validNationalId(n)){toast("کد ملی واردشده معتبر نیست.");return;}
            if(j.isEmpty()) j="ثبت نشده";
            if(db.addMember(n,f,l,m,j)){new AlertDialog.Builder(this).setTitle("ثبت موفق").setMessage("عضو با موفقیت ثبت شد.").setPositiveButton("باشه",(d,w)->showMembers()).show();} else toast("این کد ملی قبلاً ثبت شده است.");
        }));
    }
    private String toEnglishDigits(String s) { return s.replace('۰','0').replace('۱','1').replace('۲','2').replace('۳','3').replace('۴','4').replace('۵','5').replace('۶','6').replace('۷','7').replace('۸','8').replace('۹','9').replace('٠','0').replace('١','1').replace('٢','2').replace('٣','3').replace('٤','4').replace('٥','5').replace('٦','6').replace('٧','7').replace('٨','8').replace('٩','9'); }
    private boolean validNationalId(String code) { if(code.length()!=10 || code.matches("(\\d)\\1{9}")) return false; int sum=0; for(int i=0;i<9;i++) sum+=(code.charAt(i)-'0')*(10-i); int r=sum%11, c=code.charAt(9)-'0'; return (r<2 && c==r)||(r>=2 && c==11-r); }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}

    private long[] memberIds;
    private android.widget.Spinner memberPicker() {
        android.widget.Spinner sp = new android.widget.Spinner(this);
        java.util.ArrayList<String> names = new java.util.ArrayList<>();
        java.util.ArrayList<Long> ids = new java.util.ArrayList<>();
        try (Cursor c = db.getMembers("")) { while(c.moveToNext()) {
            if(c.getInt(5)!=1) continue;
            ids.add(c.getLong(0)); names.add(c.getString(2)+" "+c.getString(3)+" - "+c.getString(1));
        }}
        memberIds = new long[ids.size()]; for(int i=0;i<ids.size();i++) memberIds[i]=ids.get(i);
        android.widget.ArrayAdapter<String> a = new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); sp.setAdapter(a); body.addView(sp); return sp;
    }
    private long amount(EditText e) {
        try { long n=Long.parseLong(toEnglishDigits(e.getText().toString().trim())); return n>0?n:0; } catch(Exception ex){return 0;}
    }
    private void showLoan() {
        base("ثبت تسهیلات"); android.widget.Spinner sp=memberPicker();
        EditText principal=field("مبلغ اصل وام (تومان)",InputType.TYPE_CLASS_NUMBER);
        EditText count=field("تعداد اقساط",InputType.TYPE_CLASS_NUMBER);
        EditText interval=field("فاصله اقساط به ماه (مثلاً ۱)",InputType.TYPE_CLASS_NUMBER);
        EditText date=field("تاریخ پرداخت (۱۴۰۵/۰۹/۲۸)",InputType.TYPE_CLASS_TEXT);
        body.addView(text("کارمزد: ۳٪ از اصل وام",16,ink,true));
        body.addView(button("ذخیره تسهیلات",()->{
            long p=amount(principal), n=amount(count), m=amount(interval); String d=toEnglishDigits(date.getText().toString().trim());
            if(sp.getSelectedItemPosition()<0||p<=0||p>Long.MAX_VALUE/10||n<=0||n>1200||m<=0||m>120||!d.matches("[0-9]{4}/[0-9]{2}/[0-9]{2}")){toast("اطلاعات تسهیلات را کامل و صحیح وارد کنید.");return;}
            long id=db.addLoan(memberIds[sp.getSelectedItemPosition()],p*10,(int)n,(int)m,d);
            if(id!=-1){toast("تسهیلات ثبت شد.");showLoans();}else toast("خطا در ثبت تسهیلات");
        }));
    }
    private void showTransaction() {
        base("ثبت تراکنش"); android.widget.Spinner sp=memberPicker();
        android.widget.Spinner kind=new android.widget.Spinner(this);
        String[] kinds={"دریافت","پرداخت"};
        android.widget.ArrayAdapter<String> ka=new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_item,kinds); ka.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);kind.setAdapter(ka);body.addView(kind);
        android.widget.Spinner cat=new android.widget.Spinner(this);
        String[] cats={"سهم عضویت ماهانه","پرداخت قسط تسهیلات","تسویه کامل حساب عضو","عودت مانده سهام عضویت","سایر موارد"};
        android.widget.ArrayAdapter<String> ca=new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_item,cats);ca.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);cat.setAdapter(ca);body.addView(cat);
        EditText a=field("مبلغ (تومان)",InputType.TYPE_CLASS_NUMBER); EditText date=field("تاریخ (۱۴۰۵/۰۹/۲۸)",InputType.TYPE_CLASS_TEXT); EditText note=field("توضیحات",InputType.TYPE_CLASS_TEXT);
        body.addView(button("ذخیره تراکنش",()->{
            long v=amount(a);String d=toEnglishDigits(date.getText().toString().trim());
            if(sp.getSelectedItemPosition()<0||v<=0||v>Long.MAX_VALUE/10||!d.matches("[0-9]{4}/[0-9]{2}/[0-9]{2}")){toast("عضو، مبلغ و تاریخ را بررسی کنید.");return;}
            long id=db.addTransaction(memberIds[sp.getSelectedItemPosition()],kinds[kind.getSelectedItemPosition()],cats[cat.getSelectedItemPosition()],v*10,d,note.getText().toString());
            if(id!=-1){toast("تراکنش ثبت شد.");showTransactions();}else toast("خطا در ثبت تراکنش");
        }));
    }
    private void showLoans() {
        base("فهرست تسهیلات");try(Cursor c=db.getLoans()){while(c.moveToNext()){
            long p=c.getLong(3); int n=c.getInt(4);
            body.addView(text(c.getString(1)+" "+c.getString(2)+"\nاصل وام: "+(p/10)+" تومان | اقساط: "+n+"\nتاریخ: "+c.getString(5)+" | کارمزد: ۳٪",16,ink,true));
        }}
        body.addView(button("ثبت تسهیلات",this::showLoan));
    }
    private void showTransactions() {
        base("فهرست تراکنش‌ها");try(Cursor c=db.getTransactions()){while(c.moveToNext()){
            body.addView(text(c.getString(1)+" "+c.getString(2)+" | "+c.getString(3)+"\n"+c.getString(4)+" | "+(c.getLong(5)/10)+" تومان\n"+c.getString(6),16,ink,true));
        }}body.addView(button("ثبت تراکنش",this::showTransaction));
    }
}
