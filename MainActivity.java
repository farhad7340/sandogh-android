package ir.sandogh.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

public class MainActivity extends Activity {
    private int navy, teal, pale, ink;
    private int accentDark, accentLight, mid, light, soft;
    private static final String[] THEME_NAMES = {"سرمه‌ای و فیروزه‌ای", "بنفش و طلایی", "سبز تیره و سبز روشن"};
    private void loadTheme() {
        int theme = prefs == null ? 0 : prefs.getInt("theme", 0);
        navy = theme == 1 ? 0xff382052 : theme == 2 ? 0xff123c35 : 0xff101d35;
        teal = theme == 1 ? 0xffc48b22 : theme == 2 ? 0xff22966c : 0xff00a8b5;
        accentDark = blend(navy, teal, 0.30f);
        mid = blend(navy, teal, 0.65f);
        accentLight = blend(navy, teal, 0.85f);
        pale = blend(teal, Color.WHITE, 0.92f);
        light = blend(teal, Color.WHITE, 0.84f);
        soft = blend(teal, Color.WHITE, 0.94f);
        ink = blend(navy, Color.BLACK, 0.08f);
    }
    private int blend(int a, int b, float t) {
        return Color.rgb((int)(Color.red(a)*(1-t)+Color.red(b)*t),
            (int)(Color.green(a)*(1-t)+Color.green(b)*t),
            (int)(Color.blue(a)*(1-t)+Color.blue(b)*t));
    }

    private DatabaseHelper db;
    private LinearLayout root, body;
    private String selectedMemberDocumentName;
    private byte[] selectedMemberDocumentData;
    private TextView memberDocumentLabel;
    private SharedPreferences prefs;

    private static class MemberSelection {
        AutoCompleteTextView input;
        HashMap<String, Long> ids = new HashMap<>();
        long selectedId() {
            Long id = ids.get(input.getText().toString().trim());
            return id == null ? -1 : id;
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("sandogh_settings", MODE_PRIVATE);
        loadTheme();
        getWindow().setStatusBarColor(navy);
        getWindow().setNavigationBarColor(navy);
        db = new DatabaseHelper(this, fundFile());
        ReminderReceiver.start(this);
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 801);
        }
        prefs = getSharedPreferences("sandogh_settings", MODE_PRIVATE);
        if (!fundRegistry().getBoolean("initial_name_set",false)) {
            // Existing installations must not be interrupted by onboarding after an update.
            if (prefs.contains("pin_hash") || prefs.getBoolean("pin_disabled",false)) {
                fundRegistry().edit().putBoolean("initial_name_set",true).apply();
                continueStartup();
            } else { showInitialFundName(); return; }
        }
        continueStartup();
    }

    private boolean unlocked = false;
    private String pinHash(String pin, String salt) {
        try {
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(pin.toCharArray(), android.util.Base64.decode(salt, android.util.Base64.NO_WRAP), 120000, 256);
            byte[] hash = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            spec.clearPassword();
            return android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private void savePin(String pin) {
        byte[] salt = new byte[16]; new java.security.SecureRandom().nextBytes(salt);
        String encoded = android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP);
        prefs.edit().putString("pin_salt", encoded).putString("pin_hash", pinHash(pin, encoded)).apply();
    }
    private boolean checkPin(String pin) {
        String salt = prefs.getString("pin_salt", "");
        return !salt.isEmpty() && java.security.MessageDigest.isEqual(
            pinHash(pin, salt).getBytes(java.nio.charset.StandardCharsets.UTF_8),
            prefs.getString("pin_hash", "").getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    private EditText pinField(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        return e;
    }
    private void lockScreen(boolean setup) {
        unlocked = false;
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL); layout.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        layout.setGravity(Gravity.CENTER); layout.setPadding(dp(24),dp(24),dp(24),dp(24));
        layout.setBackgroundColor(pale);
        layout.addView(text(setup ? "تعیین رمز ورود" : "ورود به صندوق", 24, navy, true));
        EditText pin = pinField("رمز حداقل ۴ رقمی"); layout.addView(pin);
        EditText confirm = pinField("تکرار رمز");
        if (setup) layout.addView(confirm);
        layout.addView(button(setup ? "ثبت رمز و ورود" : "ورود با رمز", () -> {
            String p = pin.getText().toString();
            if (setup) {
                if (p.length() < 4 || !p.equals(confirm.getText().toString())) { toast("رمز حداقل ۴ رقم و تکرار آن یکسان باشد."); return; }
                savePin(p);
            } else if (!checkPin(p)) { pin.setText(""); toast("رمز نادرست است."); return; }
            unlocked = true; showDashboard();
        }));
        if (!setup && prefs.getBoolean("fingerprint", false) && android.os.Build.VERSION.SDK_INT >= 28) {
            layout.addView(button("ورود با اثر انگشت", this::fingerprintLogin));
        }
        setContentView(layout);
        pin.requestFocus();
        if (setup || !prefs.getBoolean("fingerprint", false) || android.os.Build.VERSION.SDK_INT < 28) {
            pin.post(() -> {
                if (!unlocked && pin.isAttachedToWindow()) {
                    android.view.inputmethod.InputMethodManager ime = (android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
                    if (ime != null) ime.showSoftInput(pin, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                }
            });
        }
        if (!setup && prefs.getBoolean("fingerprint", false) && android.os.Build.VERSION.SDK_INT >= 28) fingerprintLogin();
    }
    @android.annotation.TargetApi(28)
    private void fingerprintLogin() {
        if (android.os.Build.VERSION.SDK_INT < 28) return;
        try {
            android.hardware.biometrics.BiometricPrompt prompt = new android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("ورود به صندوق").setSubtitle("اثر انگشت خود را تأیید کنید")
                .setNegativeButton("ورود با رمز", getMainExecutor(), (d,w) -> {}).build();
            prompt.authenticate(new android.os.CancellationSignal(), getMainExecutor(),
                new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult result) {
                        unlocked = true; showDashboard();
                    }
                });
        } catch (Exception e) { toast("اثر انگشت در دسترس نیست؛ از رمز استفاده کنید."); }
    }
    @Override protected void onStop() {
        super.onStop();
        // Keep the current session and form intact when returning from another app.
    }
    @Override protected void onRestart() {
        super.onRestart();
        if (!unlocked) lockScreen(!prefs.contains("pin_hash"));
    }
    @Override public void onBackPressed() {
        if(!unlocked) { super.onBackPressed(); return; }
        switch(currentPage) {
            case "صفحه اصلی صندوق": case "مدیریت صندوق‌ها": case "صندوق من": confirmExit(); break;
            case "ثبت وام اضطراری": showEmergency(); break;
            case "ثبت عضو جدید": showMembers(); break;
            case "ثبت تسهیلات": showLoans(); break;
            case "ثبت واریز به سپرده": case "ثبت برداشت از سپرده": showMembers(); break;
            case "ثبت تراکنش": showTransactions(); break;
            default: showDashboard(); break;
        }
    }
    private int getFee() { return prefs.getInt("loan_fee", 3); }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(faDigits(s)); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.RIGHT); t.setTextDirection(View.TEXT_DIRECTION_RTL);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(8, 8, 8, 8);
        return t;
    }

    private Button button(String s, Runnable action) {
        Button b = new Button(this); b.setText(faDigits(s)); b.setTextColor(Color.WHITE);
        b.setAllCaps(false); b.setBackgroundTintList(null);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), panel(mid,14), null));
        b.setMinHeight(dp(48)); b.setElevation(dp(1));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private android.graphics.drawable.GradientDrawable panel(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private android.graphics.drawable.GradientDrawable gradient(int start,int end,int radius) {
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,new int[]{start,end});
        d.setCornerRadius(dp(radius)); return d;
    }
    private android.graphics.drawable.GradientDrawable surfaceCard(int start,int end,int radius) {
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{start,end});
        d.setCornerRadius(dp(radius)); d.setStroke(dp(1),0xff67c9d2); return d;
    }
    private android.graphics.drawable.GradientDrawable accentPill() {
        android.graphics.drawable.GradientDrawable d=gradient(0xff32d4d1,0xff008da7,18);
        d.setStroke(dp(1),0xff8bf5ed); return d;
    }
    private String currentPage="";
    private android.widget.PopupWindow drawerWindow;
    private void base(String title) {
        currentPage=title;
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(pale);
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(10),dp(8),dp(12),dp(8));
        header.setBackground(gradient(navy,accentDark,0));
        TextView menu=text("⌂",29,Color.WHITE,true);
        menu.setGravity(Gravity.CENTER);
        header.addView(menu,new LinearLayout.LayoutParams(dp(54),dp(52)));
        TextView heading=text(title,20,Color.WHITE,true);
        heading.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        header.addView(heading,new LinearLayout.LayoutParams(0,dp(52),1));
        menu.setContentDescription("صفحه اصلی");
        menu.setOnClickListener(v->{ if(!currentPage.equals("صفحه اصلی صندوق")) showDashboard(); });
        root.addView(header);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        body=new LinearLayout(this);
        body.setPadding(dp(14),dp(14),dp(14),dp(24));
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    private static final String FIRST_FUND="sandogh_local.db";
    private SharedPreferences fundRegistry() { return getSharedPreferences("fund_registry",MODE_PRIVATE); }
    private String fundFile() { return fundRegistry().getString("active",FIRST_FUND); }
    private String fundName() { return fundRegistry().getString("name_"+fundFile(),"صندوق مهر و همبستگی قشم"); }
    private void switchFund(String file) {
        if(file.equals(fundFile())) { showDashboard(); return; }
        db.close();
        fundRegistry().edit().putString("active",file).commit();
        db=new DatabaseHelper(this,file);
        showDashboard();
    }
    private java.util.ArrayList<String> fundFiles() {
        SharedPreferences reg=fundRegistry();
        java.util.ArrayList<String> files=new java.util.ArrayList<>();
        if(!reg.getBoolean("removed_"+FIRST_FUND,false)) files.add(FIRST_FUND);
        files.addAll(reg.getStringSet("files",new java.util.HashSet<String>()));
        java.text.Collator coll=java.text.Collator.getInstance(new java.util.Locale("fa","IR"));
        java.util.Collections.sort(files,(a,b)->coll.compare(fundLabel(a),fundLabel(b)));
        return files;
    }
    private String fundLabel(String file) {
        return fundRegistry().getString("name_"+file,"صندوق مهر و همبستگی قشم");
    }
    private String normalizedFund(String s) {
        return s.trim().replace('ي','ی').replace('ك','ک').replace("\u200c"," ");
    }
    private void showFunds() {
        base("مدیریت صندوق‌ها");
        EditText search=new EditText(this);
        search.setSingleLine(true); search.setHint("جستجوی نام صندوق");
        search.setGravity(Gravity.RIGHT); search.setTextDirection(View.TEXT_DIRECTION_RTL);
        body.addView(search);
        LinearLayout list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list);
        Runnable refresh=()->{
            list.removeAllViews();
            String query=normalizedFund(search.getText().toString());
            for(String file:fundFiles()) {
                String name=fundLabel(file);
                if(!normalizedFund(name).contains(query)) continue;
                boolean disabled=fundRegistry().getBoolean("disabled_"+file,false);
                LinearLayout row=new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL); row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                row.setPadding(dp(6),dp(4),dp(6),dp(4)); row.setBackground(panel(light,16));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(5),0,dp(5));
                list.addView(row,lp);
                Button open=button(name+(disabled?" (غیرفعال)":""),()->{
                    if(disabled) { toast("ابتدا صندوق را فعال کنید"); return; }
                    if(file.equals(fundFile())) showDashboard(); else switchFund(file);
                });
                row.addView(open,new LinearLayout.LayoutParams(0,-2,1));
                Button more=button("⋮",()->{});
                more.setContentDescription("مدیریت صندوق "+name);
                more.setOnClickListener(v->fundMenu(file,more));
                row.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));
            }
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int b,int c){refresh.run();}
            public void afterTextChanged(Editable e){}
        });
        refresh.run();
        body.addView(button("＋ ایجاد صندوق جدید",()->{
            EditText name=new EditText(this); name.setHint("نام صندوق جدید");
            new AlertDialog.Builder(this).setTitle("ایجاد صندوق مستقل").setView(name)
                .setNegativeButton("انصراف",null).setPositiveButton("ایجاد",(d,w)->{
                    String n=name.getText().toString().trim();
                    if(n.isEmpty()) { toast("نام صندوق را وارد کنید"); return; }
                    String file="fund_"+java.util.UUID.randomUUID().toString()+".db";
                    SharedPreferences reg=fundRegistry();
                    java.util.HashSet<String> set=new java.util.HashSet<>(reg.getStringSet("files",new java.util.HashSet<String>()));
                    set.add(file); reg.edit().putStringSet("files",set).putString("name_"+file,n).commit();
                    switchFund(file);
                }).show();
        }));
    }
    private void fundMenu(String file,View anchor) {
        SharedPreferences reg=fundRegistry();
        boolean disabled=reg.getBoolean("disabled_"+file,false);
        android.widget.PopupMenu menu=new android.widget.PopupMenu(this,anchor);
        menu.getMenu().add(0,1,0,"تغییر نام صندوق");
        menu.getMenu().add(0,2,1,disabled?"فعال کردن صندوق":"غیرفعال کردن صندوق");
        menu.getMenu().add(0,3,2,"حذف صندوق");
        menu.setOnMenuItemClickListener(item->{
            if(item.getItemId()==1) {
                EditText n=new EditText(this); n.setText(fundLabel(file));
                new AlertDialog.Builder(this).setTitle("تغییر نام صندوق").setView(n)
                    .setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(d,w)->{
                        String name=n.getText().toString().trim();
                        if(name.isEmpty()) { toast("نام صندوق را وارد کنید"); return; }
                        reg.edit().putString("name_"+file,name).commit(); showFunds();
                    }).show();
            } else if(item.getItemId()==2) {
                if(!disabled && file.equals(fundFile())) { toast("ابتدا صندوق دیگری را باز کنید"); return true; }
                reg.edit().putBoolean("disabled_"+file,!disabled).commit(); showFunds();
            } else {
                if(file.equals(fundFile())) { toast("ابتدا صندوق دیگری را باز کنید"); return true; }
                new AlertDialog.Builder(this).setTitle("حذف صندوق")
                    .setMessage("تمام اطلاعات صندوق «"+fundLabel(file)+"» برای همیشه حذف می‌شود. مطمئن هستید؟")
                    .setNegativeButton("انصراف",null).setPositiveButton("حذف",(d,w)->{
                        if(!deleteDatabase(file)) { toast("حذف فایل صندوق انجام نشد"); return; }
                        java.util.HashSet<String> set=new java.util.HashSet<>(reg.getStringSet("files",new java.util.HashSet<String>()));
                        set.remove(file);
                        reg.edit().putStringSet("files",set).remove("name_"+file).remove("disabled_"+file)
                           .putBoolean("removed_"+file,true).commit(); showFunds();
                    }).show();
            }
            return true;
        }); menu.show();
    }
    private void openDrawer() {
        if(drawerWindow!=null && drawerWindow.isShowing()) { drawerWindow.dismiss(); return; }
        LinearLayout drawer=new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        drawer.setBackground(gradient(0xff08182d,0xff102b46,0));
        LinearLayout top=new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER);
        top.setPadding(dp(16),dp(22),dp(16),dp(18));
        top.setBackground(gradient(navy,accentDark,0));
        int logoId=getResources().getIdentifier("fund_logo","drawable",getPackageName());
        if(logoId!=0) {
            android.widget.ImageView logo=new android.widget.ImageView(this);
            logo.setImageResource(logoId);
            logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            top.addView(logo,new LinearLayout.LayoutParams(dp(76),dp(76)));
        }
        TextView brand=text(fundName(),20,Color.WHITE,true);
        brand.setGravity(Gravity.CENTER);
        top.addView(brand);
        TextView date=text("امروز، "+todayPersian(),14,Color.WHITE,false);
        date.setGravity(Gravity.CENTER);
        date.setBackground(panel(mid,30));
        LinearLayout.LayoutParams dateLp=new LinearLayout.LayoutParams(-1,-2);
        dateLp.setMargins(0,dp(12),0,0);
        top.addView(date,dateLp);
        drawer.addView(top);
        ScrollView menuScroll=new ScrollView(this);
        LinearLayout items=new LinearLayout(this);
        items.setOrientation(LinearLayout.VERTICAL);
        items.setPadding(dp(10),dp(10),dp(10),dp(14));
        addDrawerItem(items,"صفحه اصلی","⌂",this::showDashboard);
        addDrawerItem(items,"اعضا","♟",this::showMembers);
        addDrawerItem(items,"ثبت عضو جدید","＋",this::showAddMember);
        addDrawerItem(items,"ثبت تسهیلات","٪",this::showLoan);
        addDrawerItem(items,"فهرست تسهیلات و وام‌ها","▣",this::showLoans);
        addDrawerItem(items,"ثبت وام اضطراری","⇄",this::showEmergency);
        addDrawerItem(items,"ثبت تراکنش","↔",this::showTransaction);
        addDrawerItem(items,"گردش تراکنش‌ها","≡",this::showTransactions);
        addDrawerItem(items,"گزارش گیری","▦",this::showReports);
        addDrawerItem(items,"تنظیمات","⚙",this::showSettings);
        menuScroll.addView(items);
        drawer.addView(menuScroll,new LinearLayout.LayoutParams(-1,0,1));
        drawerWindow=new android.widget.PopupWindow(drawer,(int)(getResources().getDisplayMetrics().widthPixels*0.82),-1,true);
        drawerWindow.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.WHITE));
        drawerWindow.setElevation(dp(16));
        drawerWindow.setOutsideTouchable(true);
        drawerWindow.setAnimationStyle(android.R.style.Animation_Dialog);
        drawerWindow.showAtLocation(root,Gravity.RIGHT|Gravity.TOP,0,0);
    }
    private void addDrawerItem(LinearLayout parent,String label,String symbol,Runnable action) {
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12),dp(10),dp(12),dp(10));
        TextView icon=text(symbol,23,mid,true);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon,new LinearLayout.LayoutParams(dp(44),dp(44)));
        TextView name=text(label,17,Color.WHITE,true);
        name.setPadding(dp(10),0,dp(4),0);
        row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        row.setOnClickListener(v->{ if(drawerWindow!=null) drawerWindow.dismiss(); action.run(); });
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        View line=new View(this);
        line.setBackgroundColor(0xff24516a);
        parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private void card(String title, String value) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18),dp(12),dp(18),dp(12)); c.setBackground(surfaceCard(0xff183b59,0xff0b2038,20));
        c.setElevation(dp(2));
        c.addView(text(title,15,0xffd9f7ff,true)); c.addView(text(value,26,0xff42e2df,true));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,0,0,dp(12)); body.addView(c,lp);
    }
    private void actionTile(String label, Runnable action) {
        LinearLayout tile=new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(12),dp(10),dp(12),dp(10));
        android.graphics.drawable.GradientDrawable bg=surfaceCard(0xff173a58,0xff0a2038,18);
        bg.setStroke(dp(1),0xff2bcbd0);
        tile.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x2200A8A8),bg,null));
        tile.setElevation(dp(2));
        String symbol="‹"; int color=mid;
        if(label.contains("عضو")) {symbol="♟"; color=accentDark;}
        else if(label.contains("تسهیلات") || label.contains("وام")) {symbol="٪"; color=mid;}
        else if(label.contains("تراکنش")) {symbol="⇄"; color=teal;}
        else if(label.contains("گزارش")) {symbol="▤"; color=accentDark;}
        else if(label.contains("پشتیبان")) {symbol="☁"; color=mid;}
        else if(label.contains("تنظیم")) {symbol="⚙"; color=navy;}
        TextView icon=text(symbol,25,Color.WHITE,true);
        icon.setGravity(Gravity.CENTER); icon.setBackground(panel(color,14));
        tile.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView name=text(label,17,Color.WHITE,true); name.setPadding(dp(12),0,dp(8),0);
        tile.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        tile.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,0,0,dp(10)); body.addView(tile,lp);
    }
    private java.util.Calendar persianYearStart(int jy) {
        int[] breaks={-61,9,38,199,426,686,756,818,1111,1181,1210,1635,2060,2097,2192,2262,2324,2394,2456,3178};
        int gy=jy+621, jp=breaks[0], leapJ=-14, jump=0;
        for(int i=1;i<breaks.length;i++) {
            int jm=breaks[i]; jump=jm-jp;
            if(jy<jm) break;
            leapJ+=(jump/33)*8+(jump%33)/4; jp=jm;
        }
        int n=jy-jp;
        leapJ+=(n/33)*8+((n%33)+3)/4;
        if(jump%33==4 && jump-n==4) leapJ++;
        int leapG=gy/4-((gy/100+1)*3)/4-150;
        return new java.util.GregorianCalendar(gy,java.util.Calendar.MARCH,20+leapJ-leapG);
    }
    private String todayPersian() {
        java.util.Calendar now=java.util.Calendar.getInstance();
        String[] days={"یکشنبه","دوشنبه","سه‌شنبه","چهارشنبه","پنجشنبه","جمعه","شنبه"};
        int jy=now.get(java.util.Calendar.YEAR)-621;
        java.util.Calendar start=persianYearStart(jy);
        java.util.Calendar today=new java.util.GregorianCalendar(now.get(java.util.Calendar.YEAR),now.get(java.util.Calendar.MONTH),now.get(java.util.Calendar.DAY_OF_MONTH));
        if(today.before(start)) { jy--; start=persianYearStart(jy); }
        int diff=(int)java.util.concurrent.TimeUnit.MILLISECONDS.toDays(today.getTimeInMillis()-start.getTimeInMillis()+3600000L);
        int m=diff<186?diff/31+1:(diff-186)/30+7;
        int d=diff<186?diff%31+1:(diff-186)%30+1;
        return days[now.get(java.util.Calendar.DAY_OF_WEEK)-1]+"  |  "+faDigits(jy)+"/"+faDigits(m/10)+faDigits(m%10)+"/"+faDigits(d/10)+faDigits(d%10);
    }
    // Decorative background for the home screen only.
    private static class DashboardWaves extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b=getBounds();
            float w=b.width(), h=b.height();
            if(w<=0 || h<=0) return;
            canvas.save(); canvas.translate(b.left,b.top);
            paint.setShader(new android.graphics.LinearGradient(0,0,w,h,
                0xff10243d,0xff17647a,android.graphics.Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,w,h,paint); paint.setShader(null);
            for(int i=0;i<5;i++) {
                float y=h*(0.12f+i*0.19f);
                android.graphics.Path p=new android.graphics.Path();
                p.moveTo(0,y);
                p.cubicTo(w*.28f,y-h*.09f,w*.65f,y+h*.09f,w,y-h*.04f);
                p.lineTo(w,y+h*.08f); p.cubicTo(w*.65f,y+h*.20f,w*.28f,y+h*.02f,0,y+h*.12f); p.close();
                paint.setColor(i%2==0?0x5050a9c5:0x402ed6c4); canvas.drawPath(p,paint);
            }
            paint.setColor(Color.WHITE); canvas.restore();
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(android.graphics.ColorFilter filter) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    private String todayPersianDate() {
        String today=todayPersian();
        int separator=today.lastIndexOf('|');
        return toEnglishDigits((separator>=0?today.substring(separator+1):today).trim());
    }

    private void showDashboard() {
        base("صفحه اصلی صندوق");
        // Full dashboard canvas: the old generic app bar is replaced by a purpose-built header.
        root.getChildAt(0).setVisibility(View.GONE);
        body.setBackground(new DashboardWaves());
        body.setPadding(dp(14),dp(12),dp(14),dp(24));

        LinearLayout brand=new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        brand.setPadding(dp(14),dp(8),dp(14),dp(8));
        brand.setBackground(gradient(0xff102d4b,0xff071a31,22));
        brand.setElevation(dp(5));
        int logoId=getResources().getIdentifier("fund_logo","drawable",getPackageName());
        if(logoId!=0) {
            android.widget.ImageView logo=new android.widget.ImageView(this);
            logo.setImageResource(logoId);
            logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            android.graphics.drawable.GradientDrawable logoMask=new android.graphics.drawable.GradientDrawable();
            logoMask.setColor(Color.TRANSPARENT); logoMask.setCornerRadius(dp(13));
            logo.setBackground(logoMask); logo.setClipToOutline(true);
            brand.addView(logo,new LinearLayout.LayoutParams(dp(58),dp(58)));
        }
        LinearLayout brandText=new LinearLayout(this);
        brandText.setOrientation(LinearLayout.VERTICAL);
        brandText.setGravity(Gravity.CENTER_VERTICAL);
        TextView brandTitle=text("صندوق من",23,Color.WHITE,true);
        brandTitle.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        TextView subtitle=text(fundName(),17,0xffa8e9f2,true);
        subtitle.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        brandText.addView(brandTitle);
        brandText.addView(subtitle);
        brand.addView(brandText,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(brand);

        TextView date=text("امروز : "+todayPersian().replace("|","مورخ").trim(),18,Color.WHITE,true);
        date.setGravity(Gravity.CENTER);
        date.setBackground(accentPill());
        LinearLayout.LayoutParams dateParams=new LinearLayout.LayoutParams(-1,dp(40));
        dateParams.setMargins(dp(12),dp(10),dp(12),dp(12));
        body.addView(date,dateParams);

        long deposits=0, withdrawals=0, principal=0, received=0, paid=0, repayments=0;
        long loanCount=0, settlementPaid=0, emergencyCount=0, emergencyPaid=0;
        try(Cursor c=db.reportTransactions(-1)) {
            while(c.moveToNext()) {
                long value=c.getLong(4);
                boolean incoming="دریافت".equals(c.getString(2));
                String category=c.getString(3);
                if(incoming) received+=value; else paid+=value;
                if(incoming && "سهم عضویت ماهانه".equals(category)) deposits+=value;
                if(!incoming && "عودت مانده سهام عضویت".equals(category)) withdrawals+=value;
                if(incoming && "پرداخت قسط تسهیلات".equals(category)) repayments+=value;
                if(!incoming && "تسویه کامل حساب عضو".equals(category)) settlementPaid+=value;
            }
        }
        long totalFeesReceived=0;
        try(Cursor c=db.reportLoans(-1)) {
            while(c.moveToNext()) {
                long loanPrincipal=c.getLong(2);
                principal+=loanPrincipal;
                loanCount++;
                totalFeesReceived+=Math.round(loanPrincipal*c.getDouble(6)/100.0);
            }
        }
        try(Cursor c=db.emergencyRecords()) {
            while(c.moveToNext()) { emergencyCount++; emergencyPaid+=c.getLong(1); }
        }
        long balanceToman=(received-paid-principal)/10;

        LinearLayout summary=new LinearLayout(this);
        summary.setOrientation(LinearLayout.VERTICAL);
        summary.setPadding(dp(16),dp(12),dp(16),dp(14));
        summary.setBackground(surfaceCard(0xff123b62,0xff071b35,25));
        summary.setElevation(dp(8));
        TextView summaryTitle=text("خلاصه لحظه‌ای صندوق",22,Color.WHITE,true);
        summaryTitle.setGravity(Gravity.CENTER);
        summary.addView(summaryTitle);
        View divider=new View(this);
        divider.setBackgroundColor(0xff2b9bb5);
        LinearLayout.LayoutParams divParams=new LinearLayout.LayoutParams(-1,dp(1));
        divParams.setMargins(dp(10),dp(5),dp(10),dp(8));
        summary.addView(divider,divParams);
        LinearLayout balanceRow=new LinearLayout(this);
        balanceRow.setGravity(Gravity.CENTER_VERTICAL);
        balanceRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout balanceText=new LinearLayout(this);
        balanceText.setOrientation(LinearLayout.VERTICAL);
        balanceText.setGravity(Gravity.CENTER);
        TextView balanceLabel=text("مانده فعلی صندوق",15,0xffc7f7ff,true);
        balanceLabel.setGravity(Gravity.CENTER);
        TextView balanceValue=text(faNumber(balanceToman)+" تومان",25,Color.WHITE,true);
        balanceValue.setGravity(Gravity.CENTER);
        balanceValue.setBackground(gradient(0xff08a9b8,0xff075f8c,18));
        balanceValue.setPadding(dp(8),dp(9),dp(8),dp(9));
        if(android.os.Build.VERSION.SDK_INT>=26)
            balanceValue.setAutoSizeTextTypeUniformWithConfiguration(14,25,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        balanceText.addView(balanceLabel);
        LinearLayout.LayoutParams valueParams=new LinearLayout.LayoutParams(-1,-2);
        valueParams.setMargins(0,dp(4),0,0);
        balanceText.addView(balanceValue,valueParams);
        balanceRow.addView(balanceText,new LinearLayout.LayoutParams(0,-2,1));
        View coin=new DashboardIcon(12);
        coin.setBackground(gradient(0xff164f78,0xff092b4c,40));
        LinearLayout.LayoutParams coinParams=new LinearLayout.LayoutParams(dp(66),dp(66));
        coinParams.setMargins(dp(8),0,dp(8),0);
        balanceRow.addView(coin,coinParams);
        summary.addView(balanceRow);
        LinearLayout.LayoutParams summaryParams=new LinearLayout.LayoutParams(-1,-2);
        summaryParams.setMargins(dp(2),0,dp(2),dp(12));
        body.addView(summary,summaryParams);

        LinearLayout metrics=new LinearLayout(this);
        metrics.setOrientation(LinearLayout.VERTICAL);
        metrics.setPadding(dp(1),0,dp(1),dp(4));
        body.addView(metrics);
        metricPair(metrics,"کل اندوخته اعضا",(deposits-withdrawals)/10,"جمع دریافتی‌ها",received/10);
        metricPair(metrics,"جمع پرداختی‌ها",paid/10,"اقساط وصول‌شده",repayments/10);
        metricPair(metrics,"مجموع کارمزدهای دریافت‌شده",totalFeesReceived/10,"اقساط وصول‌نشده",Math.max(0,principal-repayments)/10);
        metricPair(metrics,"تعداد کل تسهیلات پرداختی",loanCount,"مجموع تسهیلات پرداختی",principal/10,false,true,true);
        metricPair(metrics,"تعداد کل وام‌های اضطراری",emergencyCount,
            "مجموع وام‌های اضطراری پرداخت شده",emergencyPaid,false,true,true);

        LinearLayout quick=new LinearLayout(this);
        quick.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        quick.setPadding(dp(1),0,dp(1),dp(4));
        body.addView(quick);
        dashboardStat(quick,"اعضای فعال",faDigits(db.getMemberCount()),this::showMembers);
        dashboardStat(quick,"تسهیلات فعال",faDigits(db.getActiveLoanCount()),this::showLoans);

        TextView services=text("خدمات صندوق",19,Color.WHITE,true);
        services.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        services.setPadding(dp(4),dp(6),dp(4),dp(6));
        body.addView(services);
        buildConfiguredHomeGrid();
    }

    private void metricPair(LinearLayout parent,String a,long av,String b,long bv) { metricPair(parent,a,av,b,bv,true); }
    private void metricPair(LinearLayout parent,String a,long av,String b,long bv,boolean money) { metricPair(parent,a,av,b,bv,money,money,false); }
    private void metricPair(LinearLayout parent,String a,long av,String b,long bv,boolean moneyA,boolean moneyB) { metricPair(parent,a,av,b,bv,moneyA,moneyB,false); }
    private void metricPair(LinearLayout parent,String a,long av,String b,long bv,boolean moneyA,boolean moneyB,boolean emphasizeFirstNumber) {
        LinearLayout row=new LinearLayout(this);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        String[] labels={a,b}; long[] values={av,bv};
        for(int i=0;i<2;i++) {
            LinearLayout tile=new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(5),dp(7),dp(5),dp(7));
            tile.setBackground(surfaceCard(0xff123b60,0xff071b33,19));
            tile.setElevation(dp(5));
            TextView ml=text(labels[i],13,0xffe8fbff,true);
            ml.setGravity(Gravity.CENTER);
            ml.setMinHeight(dp(36));
            if(android.os.Build.VERSION.SDK_INT>=26) ml.setAutoSizeTextTypeUniformWithConfiguration(8,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            tile.addView(ml,new LinearLayout.LayoutParams(-1,-2));
            int numberSize=(i==0 && emphasizeFirstNumber)?24:19;
            TextView mv=text(faNumber(values[i])+((i==0?moneyA:moneyB)?" تومان":""),numberSize,0xff24d9e1,true);
            mv.setGravity(Gravity.CENTER);
            tile.addView(mv,new LinearLayout.LayoutParams(-1,dp(40)));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(86),1);
            lp.setMargins(dp(4),dp(4),dp(4),dp(4));
            row.addView(tile,lp);
        }
    }

    private void homeMetric(String label,long amount) {
        LinearLayout tile=new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(panel(Color.WHITE,16));
        tile.setPadding(dp(10),dp(6),dp(10),dp(6));
        tile.setElevation(dp(2));
        tile.addView(text(label,15,ink,true));
        tile.addView(text(faNumber(amount)+" تومان",20,mid,true));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,dp(3),0,dp(6)); body.addView(tile,lp);
    }


    // Purpose-drawn line icons, independent of system fonts and emoji.
    private class DashboardIcon extends View {
        private final int kind;
        private final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        DashboardIcon(int kind) { super(MainActivity.this); this.kind=kind; }
        private void line(android.graphics.Canvas c,float x,float y,float a,float b){c.drawLine(x,y,a,b,p);}
        private void circle(android.graphics.Canvas c,float x,float y,float r){c.drawCircle(x,y,r,p);}
        private void rect(android.graphics.Canvas c,float x,float y,float a,float b,float r){c.drawRoundRect(x,y,a,b,r,r,p);}
        @Override protected void onDraw(android.graphics.Canvas c) {
            super.onDraw(c);
            c.save(); c.scale(getWidth()/44f,getHeight()/44f);
            p.setColor(Color.WHITE); p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(2.1f); p.setStrokeCap(android.graphics.Paint.Cap.ROUND); p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            switch(kind) {
                case 0:
                    circle(c,19,15,5); c.drawArc(9,22,29,36,180,180,false,p);
                    c.drawArc(24,11,34,21,-80,160,false,p); c.drawArc(25,23,37,35,190,115,false,p); break;
                case 1:
                    circle(c,18,14,5); c.drawArc(8,21,28,36,180,180,false,p);
                    line(c,31,20,31,32); line(c,25,26,37,26); break;
                case 2:
                    line(c,9,16,34,16); line(c,28,10,34,16); line(c,28,22,34,16);
                    line(c,35,28,10,28); line(c,16,22,10,28); line(c,16,34,10,28); break;
                case 3:
                    rect(c,10,9,34,35,3); line(c,15,16,29,16); line(c,15,22,29,22); line(c,15,28,24,28); break;
                case 4:
                    rect(c,8,14,36,32,3); line(c,8,19,36,19); circle(c,16,25,3); line(c,25,25,31,25); break;
                case 5:
                    rect(c,10,9,34,35,3); line(c,16,16,28,16); line(c,16,22,28,22); line(c,16,28,25,28); break;
                case 6:
                    circle(c,22,22,9); circle(c,22,22,3);
                    for(int j=0;j<8;j++){double a=j*Math.PI/4; line(c,22+(float)Math.cos(a)*10,22+(float)Math.sin(a)*10,22+(float)Math.cos(a)*14,22+(float)Math.sin(a)*14);} break;
                case 7:
                    line(c,9,34,35,34); rect(c,12,23,17,31,1); rect(c,20,16,25,31,1); rect(c,28,9,33,31,1); break;
                case 8:
                    p.setColor(0xffffc857); p.setStyle(android.graphics.Paint.Style.FILL);
                    c.drawOval(8,17,34,34,p); c.drawCircle(33,22,6,p);
                    p.setColor(Color.WHITE); p.setStyle(android.graphics.Paint.Style.STROKE);
                    circle(c,31,21,1); line(c,14,32,14,38); line(c,27,32,27,38); break;
                case 9:
                    rect(c,10,6,34,38,3); rect(c,14,10,30,17,1);
                    for(int yy=22;yy<=32;yy+=5) for(int xx=17;xx<=27;xx+=5) circle(c,xx,yy,1); break;
                case 10:
                    circle(c,22,22,14); line(c,22,20,22,31); circle(c,22,14,1); break;
                case 11:
                    rect(c,8,8,25,36,2); line(c,18,22,38,22);
                    line(c,31,15,38,22); line(c,31,29,38,22); break;
                case 12:
                    p.setStyle(android.graphics.Paint.Style.FILL); p.setColor(0xffffc857);
                    c.drawRoundRect(7,28,29,36,4,4,p); c.drawOval(7,24,29,32,p);
                    c.drawRoundRect(13,18,35,26,4,4,p); c.drawOval(13,14,35,22,p);
                    c.drawRoundRect(19,8,38,16,4,4,p); c.drawOval(19,4,38,12,p);
                    p.setColor(0xff58c98b); p.setStrokeWidth(2.4f); p.setStyle(android.graphics.Paint.Style.STROKE);
                    line(c,24,8,18,2); line(c,24,8,31,2); break;
                default:
                    circle(c,22,22,13); line(c,22,13,22,23); line(c,22,23,28,26); break;
            }
            c.restore();
        }
    }
    private void homeGrid(String[] labels,int[] iconKinds,Runnable[] actions) {
        LinearLayout row=null;
        for(int i=0;i<((labels.length+2)/3)*3;i++) {
            if(i%3==0) {
                row=new LinearLayout(this);
                row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2);
                rowParams.setMargins(dp(1),0,dp(1),0);
                body.addView(row,rowParams);
            }
            LinearLayout tile=new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(3),dp(7),dp(3),dp(7));
            tile.setMinimumHeight(dp(94));
            if(i<labels.length) {
                tile.setBackground(surfaceCard(0xff123b60,0xff071a32,20));
                tile.setElevation(dp(5));
                View icon=new DashboardIcon(iconKinds[i]);
                icon.setBackground(gradient(0xff12c9d0,0xff087b9c,30));
                LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(dp(48),dp(48));
                tile.addView(icon,iconParams);
                TextView name=text(labels[i],12,0xfff1fdff,true);
                name.setGravity(Gravity.CENTER);
                name.setPadding(0,dp(5),0,0);
                tile.addView(name);
                Runnable action=actions[i];
                tile.setOnClickListener(v->action.run());
                android.content.res.ColorStateList ripple=android.content.res.ColorStateList.valueOf(0x5546e9f2);
                tile.setForeground(new android.graphics.drawable.RippleDrawable(ripple,null,null));
            } else { tile.setVisibility(View.INVISIBLE); }
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            lp.setMargins(dp(4),dp(4),dp(4),dp(4));
            row.addView(tile,lp);
        }
    }

    private void addHomeFinanceCard(String title,String line1,String line2,String line3) {
        LinearLayout c=new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16),dp(12),dp(16),dp(12));
        c.setBackground(panel(Color.WHITE,18));
        c.setElevation(dp(2));
        c.addView(text(title,18,navy,true));
        c.addView(text(line1,15,ink,false));
        c.addView(text(line2,15,ink,false));
        c.addView(text(line3,15,mid,true));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,0,0,dp(12));
        body.addView(c,lp);
    }

    private void dashboardStat(LinearLayout parent,String label,String value,Runnable action) {
        LinearLayout tile=new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(5),dp(7),dp(5),dp(7));
        tile.setBackground(surfaceCard(0xff123b60,0xff071b33,19));
        tile.setElevation(dp(5));
        TextView sl=text(label,13,0xffe8fbff,true);
        sl.setGravity(Gravity.CENTER);
        sl.setMinHeight(dp(36));
        tile.addView(sl,new LinearLayout.LayoutParams(-1,-2));
        TextView sv=text(value,23,0xff24d9e1,true);
        sv.setGravity(Gravity.CENTER);
        tile.addView(sv,new LinearLayout.LayoutParams(-1,dp(40)));
        tile.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(86),1);
        lp.setMargins(dp(4),dp(4),dp(4),dp(4));
        parent.addView(tile,lp);
    }

    private void showSavings() {
        base("سپرده‌های اعضا");
        long total=0;
        try(Cursor members=db.getMembers("")) {
            while(members.moveToNext()) {
                long id=members.getLong(0);
                long[] info=savings(id);
                total+=info[1];
                String name=members.getString(2)+" "+members.getString(3);
                body.addView(text(name+"\nنوبت‌های واریز سهم: "+faNumber(info[0])
                    +"\nمانده اندوخته: "+faNumber(info[1])+" تومان"
                    +(members.getInt(5)==1?"":"\nعضویت لغوشده"),15,ink,true));
            }
        }
        body.addView(text("مجموع مانده اندوخته اعضا: "+faNumber(total)+" تومان",18,navy,true));
        body.addView(button("بازگشت به داشبورد",this::showDashboard));
    }

    private void showCalculator() {
        base("محاسبات تسهیلات");
        body.addView(text("محاسبه کارمزد و مبلغ اقساط بر اساس تنظیم فعلی صندوق",15,ink,false));
        EditText principal=field("مبلغ تسهیلات به تومان",InputType.TYPE_CLASS_NUMBER);
        Spinner count=new Spinner(this);
        setOptions(count,new String[]{"12","18","24","30","36","40","48"});
        body.addView(text("تعداد اقساط",14,ink,true));
        body.addView(count);
        body.addView(button("محاسبه",()->{
            long value=amount(principal);
            int installments=Integer.parseInt(count.getSelectedItem().toString());
            if(value<=0){toast("مبلغ تسهیلات را وارد کنید.");return;}
            java.math.BigInteger p=java.math.BigInteger.valueOf(value);
            java.math.BigInteger fee=p.multiply(java.math.BigInteger.valueOf(getFee()))
                .divide(java.math.BigInteger.valueOf(100));
            java.math.BigInteger net=p.subtract(fee);
            java.math.BigInteger monthly=p.divide(java.math.BigInteger.valueOf(installments));
            new AlertDialog.Builder(this).setTitle("نتیجه محاسبه")
                .setMessage("مبلغ تسهیلات: "+faNumber(value)+" تومان"
                    +"\nکارمزد ("+faNumber(getFee())+"٪): "+faNumber(fee.longValue())+" تومان"
                    +"\nمبلغ خالص پس از کسر کارمزد: "+faNumber(net.longValue())+" تومان"
                    +"\nتعداد اقساط: "+faNumber(installments)
                    +"\nمبلغ تقریبی هر قسط بر مبنای اصل تسهیلات: "+faNumber(monthly.longValue())+" تومان")
                .setPositiveButton("بستن",null).show();
        }));
    }

    private void showAbout() {
        new AlertDialog.Builder(this).setTitle("درباره صندوق من")
            .setMessage(fundName()+"\nسامانه مدیریت صندوق مهر و همبستگی قشم"
                +"\nنسخه اندروید با نگهداری آفلاین اطلاعات روی همین دستگاه.")
            .setPositiveButton("بستن",null).show();
    }

    private void showHelp() {
        new AlertDialog.Builder(this).setTitle("راهنمای استفاده")
            .setMessage("۱. ابتدا اعضا را ثبت و اطلاعات هویتی آن‌ها را تکمیل کنید."
                +"\n۲. سهم ماهانه هر عضو را در پرونده همان عضو تعیین کنید."
                +"\n۳. دریافت‌ها، پرداخت‌ها و اقساط را از بخش تراکنش‌ها ثبت کنید."
                +"\n۴. تسهیلات را از بخش ثبت تسهیلات ایجاد و وضعیت آن‌ها را پیگیری کنید."
                +"\n۵. از بخش تنظیمات، مرتباً فایل پشتیبان تهیه کنید.")
            .setPositiveButton("متوجه شدم",null).show();
    }

    private boolean backupThenExit = false;

    private void finishAfterBackup() {
        if (!backupThenExit) return;
        backupThenExit = false;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (!isFinishing()) finish();
        }, 1200);
    }

    private void confirmExit() {
        new AlertDialog.Builder(this).setTitle("خروج از برنامه")
            .setMessage("پیش از خروج، روش پشتیبان‌گیری را انتخاب کنید.")
            .setPositiveButton("پشتیبان‌گیری آنلاین",(d,w)->{
                backupThenExit=true; authorizeDrive(false);
            })
            .setNegativeButton("پشتیبان‌گیری آفلاین",(d,w)->{
                backupThenExit=true; saveOfflineBackup();
            })
            .setNeutralButton("خروج از برنامه",(d,w)->{
                backupThenExit=false; finish();
            }).show();
    }

    private void changePin() {
        LinearLayout fields = new LinearLayout(this); fields.setOrientation(LinearLayout.VERTICAL);
        EditText old = pinField("رمز فعلی"), next = pinField("رمز جدید"), again = pinField("تکرار رمز جدید");
        fields.addView(old); fields.addView(next); fields.addView(again);
        new AlertDialog.Builder(this).setTitle("تغییر رمز").setView(fields)
            .setNegativeButton("انصراف", null).setPositiveButton("ذخیره", (d,w) -> {
                String p = next.getText().toString();
                if (!checkPin(old.getText().toString()) || p.length()<4 || !p.equals(again.getText().toString())) { toast("رمزها را بررسی کنید."); return; }
                savePin(p); toast("رمز تغییر کرد.");            }).show();
    }    private void chooseTheme() {
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.VERTICAL);
        choices.setPadding(dp(16),dp(8),dp(16),dp(8));
        int[] first = {0xff101d35, 0xff382052, 0xff123c35};
        int[] second = {0xff009db5, 0xffc48b22, 0xff22966c};
        AlertDialog[] dialog = new AlertDialog[1];
        for (int i=0;i<3;i++) {
            final int selected=i;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8),dp(10),dp(8),dp(10));
            View a = new View(this); a.setBackground(panel(first[i],8));
            View b = new View(this); b.setBackground(panel(second[i],8));
            row.addView(a,new LinearLayout.LayoutParams(dp(28),dp(28)));
            row.addView(b,new LinearLayout.LayoutParams(dp(28),dp(28)));
            TextView label=text(THEME_NAMES[i]+(prefs.getInt("theme",0)==i?" ✓":""),16,ink,true);
            row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            row.setOnClickListener(v->{
                prefs.edit().putInt("theme",selected).apply();
                loadTheme();
                getWindow().setStatusBarColor(navy);
                getWindow().setNavigationBarColor(navy);
                dialog[0].dismiss();
                showSettings();
                toast("تم برنامه تغییر کرد.");
            });
            choices.addView(row);
        }
        dialog[0]=new AlertDialog.Builder(this).setTitle("انتخاب تم دو رنگ")
            .setView(choices).setNegativeButton("انصراف",null).create();
        dialog[0].show();
    }

    private void showSettings() {
        base("تنظیمات");
        body.addView(button("تغییر نام صندوق («"+fundName()+"»)",this::renameActiveFund));
        body.addView(button("پشتیبان‌گیری و بازیابی",this::showBackup));
        body.addView(button(prefs.getBoolean("pin_disabled",false) ? "فعال کردن رمز ورود" : "غیرفعال کردن رمز ورود", () -> {
            if(prefs.getBoolean("pin_disabled",false)) {
                prefs.edit().remove("pin_disabled").remove("pin_hash").remove("pin_salt").putBoolean("fingerprint",false).apply();
                lockScreen(true);
            } else {
                EditText pin=pinField("رمز فعلی");
                new AlertDialog.Builder(this).setTitle("غیرفعال کردن رمز ورود").setView(pin)
                    .setNegativeButton("انصراف",null).setPositiveButton("تأیید",(d,w)->{
                        if(!checkPin(pin.getText().toString())) { toast("رمز نادرست است."); return; }
                        prefs.edit().putBoolean("pin_disabled",true).putBoolean("fingerprint",false).apply(); showSettings();
                    }).show();            }
        }));
        if(!prefs.getBoolean("pin_disabled",false)) body.addView(button("تغییر رمز ورود", this::changePin));
        body.addView(button(prefs.getBoolean("fingerprint", false) ? "غیرفعال کردن اثر انگشت" : "فعال کردن اثر انگشت", () -> {
            if (prefs.getBoolean("fingerprint", false)) prefs.edit().putBoolean("fingerprint", false).apply();
            else {
                if (android.os.Build.VERSION.SDK_INT < 28) { toast("نیازمند اندروید ۹ یا بالاتر"); return; }
                prefs.edit().putBoolean("fingerprint", true).apply();
            }
            showSettings();
        }));

    }

    private void continueStartup() {
        if (prefs.getBoolean("pin_disabled", false)) { unlocked=true; showDashboard(); }
        else if (prefs.contains("pin_hash")) lockScreen(false);
        else lockScreen(true);
    }
    private void showInitialFundName() {
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(24),dp(24),dp(24),dp(24));
        box.setBackgroundColor(pale);
        TextView title=text("به صندوق خودتان خوش آمدید",24,navy,true);
        title.setGravity(Gravity.CENTER);
        box.addView(title);
        TextView hint=text("برای شروع، نام دلخواه صندوق را وارد کنید.",15,ink,false);
        hint.setGravity(Gravity.CENTER);
        box.addView(hint);
        EditText name=new EditText(this);
        name.setSingleLine(true); name.setHint("مثلاً صندوق مهر و همبستگی قشم");
        name.setTextDirection(View.TEXT_DIRECTION_RTL);
        box.addView(name);
        box.addView(button("ثبت نام صندوق و ادامه",()->{
            String value=normalizedFund(name.getText().toString());
            if(value.isEmpty()){toast("لطفاً نام صندوق را وارد کنید.");return;}
            fundRegistry().edit().putString("name_"+fundFile(),value).putBoolean("initial_name_set",true).commit();
            continueStartup();
        }));
        setContentView(box);
    }
    private static final String[] HOME_TAB_DEFAULTS={
        "اعضا","ثبت عضو جدید","ثبت تراکنش","ثبت تسهیلات","فهرست تسهیلات",
        "گردش تراکنش‌ها","ثبت وام اضطراری","تنظیمات","گزارش‌گیری"
    };
    private Runnable homeAction(String label) {
        switch(label) {
            case "اعضا": return this::showMembers;
            case "ثبت عضو جدید": return this::showAddMember;
            case "ثبت تراکنش": return this::showTransaction;
            case "ثبت تسهیلات": return this::showLoan;
            case "فهرست تسهیلات": return this::showLoans;
            case "گردش تراکنش‌ها": return this::showTransactions;
            case "ثبت وام اضطراری": return this::addEmergency;
            case "تنظیمات": return this::showSettings;
            case "گزارش‌گیری": return this::showReports;
            default: return ()->toast("این بخش در دسترس نیست.");
        }
    }
    private void buildConfiguredHomeGrid() {
        java.util.ArrayList<String> order=new java.util.ArrayList<>();
        String saved=prefs.getString("home_tab_order","");
        if(saved.isEmpty()) order.addAll(java.util.Arrays.asList(HOME_TAB_DEFAULTS));
        else {
            for(String item:saved.split("\\|")) if(!item.trim().isEmpty() && java.util.Arrays.asList(HOME_TAB_DEFAULTS).contains(item)) order.add(item);
            for(String item:HOME_TAB_DEFAULTS) if(!order.contains(item)) order.add(item);
        }
        java.util.HashSet<String> hidden=new java.util.HashSet<>(prefs.getStringSet("home_tab_hidden",new java.util.HashSet<String>()));
        java.util.ArrayList<String> visible=new java.util.ArrayList<>();
        for(String item:order) if(!hidden.contains(item)) visible.add(item);
        String[] labels=visible.toArray(new String[0]);
        int[] icons=new int[labels.length]; Runnable[] actions=new Runnable[labels.length];
        for(int i=0;i<labels.length;i++){ icons[i]=java.util.Arrays.asList(HOME_TAB_DEFAULTS).indexOf(labels[i]); actions[i]=homeAction(labels[i]); }
        homeGrid(labels,icons,actions);
    }
    private void manageHomeTabs() {
        java.util.ArrayList<String> order=new java.util.ArrayList<>();
        String saved=prefs.getString("home_tab_order","");
        if(saved.isEmpty()) order.addAll(java.util.Arrays.asList(HOME_TAB_DEFAULTS));
        else {
            for(String item:saved.split("\\|")) if(!item.trim().isEmpty() && java.util.Arrays.asList(HOME_TAB_DEFAULTS).contains(item)) order.add(item);
            for(String item:HOME_TAB_DEFAULTS) if(!order.contains(item)) order.add(item);
        }
        java.util.HashSet<String> hidden=new java.util.HashSet<>(prefs.getStringSet("home_tab_hidden",new java.util.HashSet<String>()));
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        TextView info=text("برای تغییر ترتیب از فلش‌ها استفاده کنید و برای نمایش یا مخفی‌سازی، تیک هر تب را تغییر دهید.",14,ink,false);
        panel.addView(info);
        Runnable[] refresh={null};
        refresh[0]=()->{
            panel.removeViews(1,panel.getChildCount()-1);
            for(int i=0;i<order.size();i++){
                final String label=order.get(i); final int index=i;
                LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                android.widget.CheckBox check=new android.widget.CheckBox(this); check.setText(label); check.setTextColor(ink); check.setChecked(!hidden.contains(label));
                check.setOnCheckedChangeListener((b,on)->{if(on)hidden.remove(label);else hidden.add(label);});
                row.addView(check,new LinearLayout.LayoutParams(0,-2,1));
                Button up=button("↑",()->{if(index>0){java.util.Collections.swap(order,index,index-1);refresh[0].run();}});
                Button down=button("↓",()->{if(index<order.size()-1){java.util.Collections.swap(order,index,index+1);refresh[0].run();}});
                row.addView(up); row.addView(down); panel.addView(row);
            }
        };
        refresh[0].run();
        new AlertDialog.Builder(this).setTitle("مدیریت تب‌های صفحه اصلی").setView(panel)
            .setNeutralButton("بازنشانی", (d,w)->{prefs.edit().remove("home_tab_order").remove("home_tab_hidden").apply();showSettings();})
            .setNegativeButton("انصراف",null)
            .setPositiveButton("ذخیره",(d,w)->{
                StringBuilder b=new StringBuilder(); for(String item:order){if(b.length()>0)b.append("|");b.append(item);}
                prefs.edit().putString("home_tab_order",b.toString()).putStringSet("home_tab_hidden",new java.util.HashSet<>(hidden)).apply();
                toast("چیدمان تب‌ها ذخیره شد.");showDashboard();
            }).show();
    }
    private void renameActiveFund() {
        EditText name=new EditText(this); name.setSingleLine(true); name.setText(fundName()); name.setSelection(name.length());
        name.setTextDirection(View.TEXT_DIRECTION_RTL);
        new AlertDialog.Builder(this).setTitle("تغییر نام صندوق").setView(name)
            .setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(d,w)->{
                String value=normalizedFund(name.getText().toString());
                if(value.isEmpty()){toast("نام صندوق نمی‌تواند خالی باشد.");return;}
                fundRegistry().edit().putString("name_"+fundFile(),value).commit();
                toast("نام صندوق تغییر کرد.");showSettings();
            }).show();
    }

    private void showMembers() {
        base("مدیریت اعضا");
        EditText search = new EditText(this); search.setSingleLine(true);
        search.setHint("جستجو با نام، کد ملی یا موبایل");
        search.setTextDirection(View.TEXT_DIRECTION_RTL); body.addView(search);
        LinearLayout results = new LinearLayout(this); results.setOrientation(LinearLayout.VERTICAL);
        body.addView(results);
        Runnable refresh = () -> {
            results.removeAllViews();
            try (Cursor c = db.getMembers(search.getText().toString())) {
                boolean found = false;
                while (c.moveToNext()) {
                    found = true;
                    long id = c.getLong(0);
                    String nid = c.getString(1);
                    String masked = nid == null ? "" : nid;
                    long[] stats = savings(id);
                    long activePrincipal = 0, paidInstallments = 0;
                    try (Cursor loans = db.reportLoans(id)) {
                        while (loans.moveToNext()) {
                            if ("ACTIVE".equals(loans.getString(5))) activePrincipal += loans.getLong(2);
                        }
                    }
                    try (Cursor transactions = db.reportTransactions(id)) {
                        while (transactions.moveToNext()) {
                            if ("دریافت".equals(transactions.getString(2)) &&
                                "پرداخت قسط تسهیلات".equals(transactions.getString(3)))
                                paidInstallments += transactions.getLong(4);
                        }
                    }
                    long remainingDebt = Math.max(0, activePrincipal - paidInstallments);
                    long monthly = db.getCurrentContribution(id,todayPersianDate());
                    String joined="ثبت نشده";
                    try(Cursor profile=db.getMember(id)) {
                        if(profile.moveToFirst() && profile.getString(5)!=null && !profile.getString(5).trim().isEmpty()) joined=profile.getString(5);
                    }
                    String name=c.getString(2)+" "+c.getString(3);
                    String familyLabel="عضو اصلی";
                    boolean subMember=false;
                    long mainMemberId=-1;
                    String relationship="";
                    try(Cursor family=db.memberFamily(id)) {
                        if(family.moveToFirst() && "SUB".equals(family.getString(0))) {
                            subMember=true;
                            relationship=family.getString(1)==null?"":family.getString(1);
                            familyLabel="عضو فرعی";
                            mainMemberId=family.getLong(6);
                        }
                    }
                    final long linkedMainId=mainMemberId;
                    final String linkedRelationship=relationship;
                    boolean active=c.getInt(5)==1;
                    LinearLayout row=new LinearLayout(MainActivity.this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setBackground(panel(subMember?0xfffff1c2:0xffd9f2df,12));
                    LinearLayout info=new LinearLayout(MainActivity.this);
                    info.setOrientation(LinearLayout.VERTICAL);
                    TextView item=text(name+"\n"+familyLabel+"\nکد ملی: "+masked+"\nموبایل: "+(c.getString(4)==null?"":c.getString(4))
                        +"\nتاریخ عضویت: "+joined
                        +"\nسهم ماهانه: "+money(monthly)+" تومان"
                        +"\nنوبت‌های واریز: "+money(stats[0])
                        +"\nموجودی اندوخته: "+money(stats[1])+" تومان"
                        +"\nتسهیلات فعال: "+money(activePrincipal/10)+" تومان"
                        +"\nمانده بدهی وام: "+money(remainingDebt/10)+" تومان"
                        +(active?"":"\nعضویت لغوشده"),15,ink,true);
                    item.setTextSize(17);
                    item.setPadding(dp(12),dp(12),dp(8),dp(6));
                    item.setOnClickListener(v->showMemberDetails(id));
                    info.addView(item);
                    if(subMember) {
                        LinearLayout relationRow=new LinearLayout(MainActivity.this);
                        relationRow.setGravity(Gravity.CENTER_VERTICAL);
                        TextView relationText=text("نسبت: "+linkedRelationship,14,ink,true);
                        relationRow.addView(relationText,new LinearLayout.LayoutParams(0,-2,1));
                        Button mainButton=button("نمایش عضو اصلی",()->showMainMemberSummary(linkedMainId));
                        relationRow.addView(mainButton,new LinearLayout.LayoutParams(-2,-2));
                        relationRow.setPadding(dp(8),0,dp(8),dp(8));
                        info.addView(relationRow);
                    }
                    row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
                    Button more=button("⋮",()->{});
                    more.setContentDescription("عملیات عضو "+name);
                    more.setOnClickListener(v->memberMenu(v,id,name,active));
                    row.addView(more,new LinearLayout.LayoutParams(dp(52),dp(52)));
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
                    lp.setMargins(0,8,0,8); results.addView(row,lp);
                }
                if (!found) results.addView(text("عضوی پیدا نشد.", 15, ink, false));
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int count, int after) {}
            public void onTextChanged(CharSequence s, int st, int before, int count) { refresh.run(); }
            public void afterTextChanged(Editable e) {}
        });
        refresh.run();
        body.setPadding(dp(14),dp(14),dp(14),dp(100));
        android.view.View scroll=root.getChildAt(1);
        root.removeView(scroll);
        android.widget.FrameLayout page=new android.widget.FrameLayout(this);
        root.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        page.addView(scroll,new android.widget.FrameLayout.LayoutParams(-1,-1));
        TextView fab=text("＋",30,Color.WHITE,true);
        fab.setGravity(Gravity.CENTER);
        fab.setContentDescription("افزودن عضو جدید");
        fab.setBackground(gradient(0xff08a9b8,0xff075f8c,40));
        fab.setElevation(dp(9));
        fab.setOnClickListener(v->showAddMember());
        android.widget.FrameLayout.LayoutParams fabParams=new android.widget.FrameLayout.LayoutParams(
            dp(58),dp(58),Gravity.BOTTOM|Gravity.RIGHT);
        fabParams.setMargins(0,0,dp(20),dp(20));
        page.addView(fab,fabParams);
    }

    private void showMainMemberSummary(long memberId) {
        if(memberId<=0) { toast("اطلاعات عضو اصلی پیدا نشد."); return; }
        try(Cursor c=db.getMember(memberId)) {
            if(!c.moveToFirst()) { toast("عضو اصلی پیدا نشد."); return; }
            String name=c.getString(2)+" "+c.getString(3);
            String nationalId=c.getString(1)==null?"":c.getString(1);
            String mobile=c.getString(4)==null?"":c.getString(4);
            String joined=c.getString(5)==null?"":c.getString(5);
            long monthly=db.getCurrentContribution(memberId,todayPersianDate());
            long[] totals=savings(memberId);
            String details="نام و نام خانوادگی: "+name
                +"\nکد ملی: "+nationalId
                +"\nشماره موبایل: "+mobile
                +"\nتاریخ عضویت: "+joined
                +"\nسهم ماهانه: "+money(monthly)+" تومان"
                +"\nتعداد نوبت‌های واریز: "+money(totals[0])
                +"\nموجودی اندوخته: "+money(totals[1])+" تومان";
            new AlertDialog.Builder(this).setTitle("اطلاعات عضو اصلی")
                .setMessage(details).setPositiveButton("بستن",null).show();
        }
    }

    private void selectMember(MemberSelection selection,long id) {
        for(java.util.Map.Entry<String,Long> e:selection.ids.entrySet()) {
            if(e.getValue()==id) { selection.input.setText(e.getKey(),false); return; }
        }
        toast("عضو فعال پیدا نشد.");
    }

    private void memberMenu(View anchor,long id,String name,boolean active) {
        String[] items={"ثبت واریز به سپرده","ثبت برداشت از سپرده","ثبت وام",
            "لیست واریزهای سپرده","لیست برداشت‌های سپرده","لیست وام‌ها","لیست اقساط",
            "ارسال گزارش","ویرایش","لغو عضویت","حذف"};
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL); panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        TextView title=text(name,21,Color.WHITE,true);
        title.setGravity(Gravity.CENTER); title.setBackground(gradient(navy,mid,0));
        title.setPadding(dp(12),dp(18),dp(12),dp(18)); panel.addView(title);
        ScrollView scroll=new ScrollView(this);
        LinearLayout rows=new LinearLayout(this); rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(12),dp(6),dp(12),dp(6)); scroll.addView(rows); panel.addView(scroll);
        AlertDialog dialog=new AlertDialog.Builder(this).setView(panel).create();
        String[] symbols={"+","−","+","≡","≡","≡","≡","↑","✎","−","×"};
        for(int i=0;i<items.length;i++){
            final int which=i;
            if(i==3 || i==7 || i==8){
                View line=new View(this); line.setBackgroundColor(Color.rgb(220,230,234));
                rows.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
            }
            boolean enabled=active || !(i<3 || i==9);
            LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8),dp(8),dp(8),dp(8));
            int color=i<3?mid:i<7?mid:i==7?Color.rgb(108,75,171):i==9?Color.rgb(210,133,22):i==10?Color.rgb(197,57,62):Color.rgb(91,106,123);
            TextView icon=text(symbols[i],20,Color.WHITE,true); icon.setGravity(Gravity.CENTER); icon.setBackground(panel(color,18));
            row.addView(icon,new LinearLayout.LayoutParams(dp(36),dp(36)));
            TextView label=text(items[i],16,ink,false); label.setPadding(dp(12),0,dp(4),0);
            row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            if(!enabled) row.setAlpha(0.4f);
            row.setEnabled(enabled);
            row.setOnClickListener(v->{
                dialog.dismiss();
                switch(which) {
                    case 0: showTransaction(id,false); break;
                    case 1: showTransaction(id,true); break;
                    case 2: showLoan(id); break;
                    case 3: memberHistory(id,name,0); break;
                    case 4: memberHistory(id,name,1); break;
                    case 5: memberHistory(id,name,2); break;
                    case 6: memberHistory(id,name,3); break;
                    case 7: report(id,true); break;
                    case 8: editMember(id); break;
                    case 9: confirmMemberAction(id,name,false); break;
                    case 10: confirmMemberAction(id,name,true); break;
                }
            });
            rows.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        dialog.show();
    }

    private void memberHistory(long id,String name,int type) {
        String[] titles={"واریزهای سپرده","برداشت‌های سپرده","وام‌ها","اقساط"};
        base(titles[type]+" - "+name);
        int count=0; long total=0;
        if(type==2) {
            try(Cursor c=db.reportLoans(id)) {
                while(c.moveToNext()) {
                    count++; total+=c.getLong(2);
                    body.addView(text("مبلغ: "+money(c.getLong(2)/10)+" تومان\nتاریخ: "+c.getString(4)
                        +"\nتعداد اقساط: "+c.getInt(3)+" | کارمزد: "+c.getDouble(6)+"٪\nوضعیت: "+c.getString(5),15,ink,true));
                }
            }
        } else if(type==3) {
            // Show scheduled installments even before any repayment is recorded.
            try(Cursor loans=db.reportLoans(id)) {
                while(loans.moveToNext()) {
                    long principal=loans.getLong(2);
                    int n=loans.getInt(3);
                    if(n<=0) continue;
                    count++;
                    body.addView(text("تسهیلات: "+money(principal/10)+" تومان"
                        +"\nتاریخ پرداخت: "+loans.getString(4)
                        +"\nتعداد اقساط: "+faNumber(n)
                        +" | وضعیت: "+loans.getString(5),16,navy,true));
                    long base=principal/n, remainder=principal%n;
                    for(int i=0;i<n;i++) {
                        long installment=base+(i<remainder?1:0);
                        body.addView(text("قسط "+faNumber(i+1)+" از "+faNumber(n)
                            +" : "+money(installment/10)+" تومان",14,ink,false));
                    }
                }
            }
            body.addView(text("پرداخت‌های ثبت‌شده اقساط",16,navy,true));
            try(Cursor c=db.reportTransactions(id)) {
                while(c.moveToNext()) {
                    if(!"دریافت".equals(c.getString(2)) || !"پرداخت قسط تسهیلات".equals(c.getString(3))) continue;
                    total+=c.getLong(4);
                    body.addView(text("پرداخت: "+money(c.getLong(4)/10)+" تومان\nتاریخ: "+c.getString(5),15,ink,false));                }
            }
        } else {            try(Cursor c=db.reportTransactions(id)) {
                while(c.moveToNext()) {
                    String kind=c.getString(2),cat=c.getString(3);
                    boolean match=type==0?"دریافت".equals(kind)&&"سهم عضویت ماهانه".equals(cat):
                        type==1?"پرداخت".equals(kind)&&"عودت مانده سهام عضویت".equals(cat):
                        "دریافت".equals(kind)&&"پرداخت قسط تسهیلات".equals(cat);
                    if(!match) continue;
                    count++; total+=c.getLong(4);
                    body.addView(text("مبلغ: "+money(c.getLong(4)/10)+" تومان\nتاریخ: "+c.getString(5)
                        +"\nتوضیحات: "+(c.getString(6)==null?"":c.getString(6)),15,ink,true));
                    long tid=c.getLong(7);                    try(Cursor r=db.receipt(tid)) { if(r.moveToFirst()) {
                        String filename=r.getString(0);
                        body.addView(button("دریافت رسید: "+filename,()->exportReceipt(tid,filename)));
                    }}
                }
            }
        }
        if(count==0) body.addView(text("سابقه‌ای ثبت نشده است.",15,ink,false));
        body.addView(text(type==3?"تعداد تسهیلات: "+faNumber(count)+" | جمع اقساط پرداخت‌شده: "+money(total/10)+" تومان":"تعداد: "+faNumber(count)+" | جمع: "+money(total/10)+" تومان",17,navy,true));
        body.addView(button("بازگشت به اعضا",this::showMembers));
    }

    private void confirmMemberAction(long id,String name,boolean delete) {
        new AlertDialog.Builder(this).setTitle(delete?"حذف عضو":"لغو عضویت")
            .setMessage(delete?"عضو «"+name+"» حذف شود؟ در صورت داشتن سابقه مالی، حذف مجاز نیست.":
                "عضویت «"+name+"» لغو شود؟ سوابق مالی حفظ می‌شود.")
            .setNegativeButton("انصراف",null).setPositiveButton("تأیید",(d,w)->{
                boolean ok=delete?db.deleteMember(id):db.setMemberActive(id,false);
                toast(ok?"عملیات انجام شد.":"عملیات انجام نشد؛ ممکن است عضو سابقه مالی داشته باشد.");
                showMembers();
            }).show();
    }

    private void editMember(long id) {
        try(Cursor c=db.getMember(id)) {
            if(!c.moveToFirst()) return;
            base("ویرایش عضو");
            body.addView(text("پرونده عضو",19,navy,true));
            EditText first=field("نام",InputType.TYPE_CLASS_TEXT); first.setText(c.getString(2));
            EditText last=field("نام خانوادگی",InputType.TYPE_CLASS_TEXT); last.setText(c.getString(3));
            EditText nid=field("کد ملی ۱۰ رقمی",InputType.TYPE_CLASS_NUMBER); nid.setText(c.getString(1));
            EditText mobile=field("شماره موبایل",InputType.TYPE_CLASS_PHONE); mobile.setText(c.getString(4));
            EditText joined=field("تاریخ عضویت",InputType.TYPE_CLASS_TEXT); joined.setText(c.getString(5));
            body.addView(text("نوع عضویت",14,ink,true)); Spinner memberType=new Spinner(this); setOptions(memberType,new String[]{"عضو اصلی","عضو فرعی"}); body.addView(memberType);
            body.addView(text("معرف (فقط از اعضای اصلی)",14,ink,true)); MemberSelection introducer=memberPicker(false,true); introducer.input.setHint("نام یا کد ملی عضو اصلی معرف را انتخاب کنید");
            body.addView(text("نسبت با معرف",14,ink,true)); String[] relations={"همسر","فرزند","پدر","مادر","خواهر","برادر","بستگان","آشنا"}; Spinner relationship=new Spinner(this); setOptions(relationship,relations); body.addView(relationship);
            EditText relationshipNote=field("توضیحات نسبت (اختیاری)",InputType.TYPE_CLASS_TEXT);
            boolean subExisting="SUB".equals(c.getString(7)); memberType.setSelection(subExisting?1:0);
            if(subExisting) { long intro=c.isNull(8)?-1:c.getLong(8); if(intro>0) selectMember(introducer,intro); String rel=c.getString(9); if(rel!=null) for(int ri=0;ri<relations.length;ri++) if(relations[ri].equals(rel)) relationship.setSelection(ri); relationshipNote.setText(c.getString(10)); }
            Runnable familyVisibility=()->{boolean sub=memberType.getSelectedItemPosition()==1; introducer.input.setVisibility(sub?View.VISIBLE:View.GONE); relationship.setVisibility(sub?View.VISIBLE:View.GONE); relationshipNote.setVisibility(sub?View.VISIBLE:View.GONE);};
            memberType.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long row){familyVisibility.run();} public void onNothingSelected(android.widget.AdapterView<?> a){}}); familyVisibility.run();
            long current=db.getCurrentContribution(id,todayPersianDate());
            selectedMemberDocumentName=null; selectedMemberDocumentData=null;
            final boolean[] removeExistingDocument={false};
            memberDocumentLabel=text("در حال بررسی مدرک عضو...",14,ink,false);
            body.addView(memberDocumentLabel);
            boolean hasDocument=false;
            try(Cursor doc=db.document("member",id)) {
                if(doc.moveToFirst()) {
                    hasDocument=true;
                    memberDocumentLabel.setText(faDigits("مدرک فعلی: "+doc.getString(0)));
                } else memberDocumentLabel.setText("برای این عضو هنوز مدرکی ثبت نشده است.");
            }
            body.addView(button("بارگذاری یا جایگزینی مدرک",()->{
                removeExistingDocument[0]=false;
                android.content.Intent pick=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                pick.setType("*/*");
                startActivityForResult(pick,812);
            }));
            if(hasDocument) body.addView(button("حذف مدرک فعلی",()->{
                removeExistingDocument[0]=true;
                selectedMemberDocumentName=null; selectedMemberDocumentData=null;
                memberDocumentLabel.setText("مدرک فعلی هنگام ذخیره تغییرات حذف می‌شود.");
            }));
            body.addView(text("سهم ماهانه فعلی: "+money(current)+" تومان",15,ink,true));
            body.addView(button("ذخیره تغییرات",()->{
                String n=toEnglishDigits(nid.getText().toString().trim());
                String f=first.getText().toString().trim(), l=last.getText().toString().trim();
                String j=toEnglishDigits(joined.getText().toString().trim());
                if(f.isEmpty()||l.isEmpty()||!n.matches("[0-9]{10}")||!validNationalId(n)) {toast("نام و کد ملی را بررسی کنید.");return;}
                if(j.isEmpty()) j="ثبت نشده";
                if(!j.equals("ثبت نشده")&&!validDate(j)) {toast("تاریخ عضویت معتبر نیست.");return;}
                boolean isSub=memberType.getSelectedItemPosition()==1; long introId=isSub?introducer.selectedId():0;
                if(isSub && (introId<0 || introId==id)){toast("برای عضو فرعی، معرف اصلی دیگری انتخاب کنید.");return;}
                if(db.updateMemberProfile(id,n,f,l,mobile.getText().toString().trim(),j,isSub?"SUB":"MAIN",introId,isSub?relationship.getSelectedItem().toString():"",relationshipNote.getText().toString().trim())) {
                    boolean documentOk=true;
                    if(selectedMemberDocumentData!=null && selectedMemberDocumentName!=null)
                        documentOk=db.replaceDocument("member",id,selectedMemberDocumentName,selectedMemberDocumentData);
                    else if(removeExistingDocument[0])
                        documentOk=db.deleteDocument("member",id);
                    if(documentOk) toast("اطلاعات و مدرک عضو ذخیره شد.");
                    else toast("اطلاعات عضو ذخیره شد، اما تغییر مدرک انجام نشد.");
                    selectedMemberDocumentName=null; selectedMemberDocumentData=null;
                    showMembers();
                } else toast("ویرایش انجام نشد؛ کد ملی تکراری است یا خطایی رخ داده است.");
            }));
            body.addView(button("تغییر مبلغ سهم ماهانه",()->showChangeContribution(id,current)));
            body.addView(button("بازگشت",this::showMembers));
        }
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(this); e.setHint(hint); e.setInputType(type);
        e.setSingleLine(true); e.setTextDirection(View.TEXT_DIRECTION_RTL);
        body.addView(e);
        if (hint.contains("مبلغ") && type == InputType.TYPE_CLASS_NUMBER) formatAmount(e);
        if (hint.contains("تاریخ")) datePicker(e);
        return e;
    }

    private void formatAmount(EditText e) {
        e.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789۰۱۲۳۴۵۶۷۸۹,"));
        e.addTextChangedListener(new TextWatcher() {
            boolean busy;
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int b,int c) {}
            public void afterTextChanged(Editable v) {
                if (busy) return;
                String raw=toEnglishDigits(v.toString()).replace(",", "");
                if (raw.isEmpty()) return;
                try {
                    String formatted=faDigits(String.format(Locale.US,"%,d",Long.parseLong(raw)));
                    if (!formatted.equals(v.toString())) {
                        busy=true; v.replace(0,v.length(),formatted); e.setSelection(v.length()); busy=false;
                    }
                } catch (NumberFormatException ignored) {}
            }
        });
    }
    private void setOptions(Spinner sp,String[] options) {
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,options);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); sp.setAdapter(a);
    }
    private void datePicker(EditText e) {
        e.setFocusable(false); e.setClickable(true);
        e.setOnClickListener(v -> {
            LinearLayout box=new LinearLayout(this);
            box.setOrientation(LinearLayout.HORIZONTAL); box.setPadding(dp(16),dp(12),dp(16),dp(12));
            String[] years=new String[151], months=new String[12], days=new String[31];
            for(int i=0;i<years.length;i++) years[i]=faDigits(String.valueOf(1350+i));
            for(int i=0;i<12;i++) months[i]=faDigits(String.format(Locale.US,"%02d",i+1));
            for(int i=0;i<31;i++) days[i]=faDigits(String.format(Locale.US,"%02d",i+1));
            Spinner y=new Spinner(this), m=new Spinner(this), d=new Spinner(this);
            setOptions(y,years); setOptions(m,months); setOptions(d,days);
            String today=toEnglishDigits(todayPersianDate());
            String initial=e.getText().toString().trim();
            if(initial.isEmpty()) initial=today;
            int yy=1405, mm=1, dd=1;
            String[] old=toEnglishDigits(initial).split("/");
            try { if(old.length==3){yy=Integer.parseInt(old[0]);mm=Integer.parseInt(old[1]);dd=Integer.parseInt(old[2]);} } catch(Exception ignored){}
            y.setSelection(Math.max(0,Math.min(150,yy-1350))); m.setSelection(Math.max(0,Math.min(11,mm-1))); d.setSelection(Math.max(0,Math.min(30,dd-1)));
            box.addView(y,new LinearLayout.LayoutParams(0,-2,1)); box.addView(m,new LinearLayout.LayoutParams(0,-2,1)); box.addView(d,new LinearLayout.LayoutParams(0,-2,1));
            new AlertDialog.Builder(this).setTitle("انتخاب تاریخ شمسی (سال / ماه / روز)").setView(box)
                .setNegativeButton("انصراف",null).setPositiveButton("تأیید",(dialog,w)->{
                    int year=1350+y.getSelectedItemPosition(), month=1+m.getSelectedItemPosition(), day=1+d.getSelectedItemPosition();
                    String candidate=String.format(Locale.US,"%04d/%02d/%02d",year,month,day);
                    if(!validDate(candidate)){toast("روز انتخاب‌شده برای این ماه معتبر نیست.");return;}
                    e.setText(faDigits(candidate));
                }).show();
        });
    }

    private void showAddMember() {
        base("ثبت عضو جدید");
        body.addView(text("پرونده عضو", 19, navy, true));
        EditText first = field("نام", InputType.TYPE_CLASS_TEXT);
        EditText last = field("نام خانوادگی", InputType.TYPE_CLASS_TEXT);
        EditText nid = field("کد ملی ۱۰ رقمی", InputType.TYPE_CLASS_NUMBER);
        EditText mobile = field("شماره موبایل", InputType.TYPE_CLASS_PHONE);
        EditText joined = field("تاریخ عضویت (مثلاً ۱۴۰۵/۰۹/۲۷)", InputType.TYPE_CLASS_TEXT);
        EditText monthly = field("مبلغ سهم ماهانه اولیه به تومان (مثلاً ۵۰۰۰۰۰)", InputType.TYPE_CLASS_NUMBER);
        body.addView(text("مبلغ سهم ماهانه برای هر عضو مستقل است و بعداً قابل افزایش یا کاهش خواهد بود.", 13, ink, false));
        body.addView(text("نوع عضویت",14,ink,true)); Spinner memberType=new Spinner(this); setOptions(memberType,new String[]{"عضو اصلی","عضو فرعی"}); body.addView(memberType);
        body.addView(text("معرف (فقط از اعضای اصلی)",14,ink,true)); MemberSelection introducer=memberPicker(false,true); introducer.input.setHint("نام یا کد ملی عضو اصلی معرف را انتخاب کنید");
        body.addView(text("نسبت با معرف",14,ink,true)); Spinner relationship=new Spinner(this); setOptions(relationship,new String[]{"همسر","فرزند","پدر","مادر","خواهر","برادر","بستگان","آشنا"}); body.addView(relationship);
        EditText relationshipNote=field("توضیحات نسبت (اختیاری)",InputType.TYPE_CLASS_TEXT);
        Runnable familyVisibility=()->{boolean sub=memberType.getSelectedItemPosition()==1; introducer.input.setVisibility(sub?View.VISIBLE:View.GONE); relationship.setVisibility(sub?View.VISIBLE:View.GONE); relationshipNote.setVisibility(sub?View.VISIBLE:View.GONE);};
        memberType.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long row){familyVisibility.run();} public void onNothingSelected(android.widget.AdapterView<?> a){}}); familyVisibility.run();
        selectedMemberDocumentName=null; selectedMemberDocumentData=null;
        memberDocumentLabel=text("هنوز مدرکی انتخاب نشده است",13,ink,false);
        body.addView(memberDocumentLabel);
        body.addView(button("بارگذاری مدارک",()->{
            android.content.Intent pick=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            pick.setType("*/*");
            startActivityForResult(pick,812);
        }));
        body.addView(button("ذخیره عضو", () -> {
            String f = first.getText().toString().trim();
            String l = last.getText().toString().trim();
            String n = toEnglishDigits(nid.getText().toString().trim());
            String m = mobile.getText().toString().trim();
            String j = toEnglishDigits(joined.getText().toString().trim());
            long share = amount(monthly);
            if (f.isEmpty() || l.isEmpty()) { toast("نام و نام خانوادگی را وارد کنید."); return; }
            if (!n.matches("[0-9]{10}") || !validNationalId(n)) { toast("کد ملی معتبر ۱۰ رقمی وارد کنید."); return; }
            if (j.isEmpty()) j = "ثبت نشده";
            final String joinedDate = j;
            boolean isSub=memberType.getSelectedItemPosition()==1; long introId=isSub?introducer.selectedId():0;
            if(isSub && introId<0){toast("برای عضو فرعی، معرف اصلی را انتخاب کنید.");return;}
            if (db.addMember(n, f, l, m, j, share, selectedMemberDocumentName, selectedMemberDocumentData,isSub?"SUB":"MAIN",introId,isSub?relationship.getSelectedItem().toString():"",relationshipNote.getText().toString().trim())) {
                selectedMemberDocumentName=null; selectedMemberDocumentData=null;
                String fullName = f + " " + l;
                String welcome = "«صندوق مهر و همبستگی قشم»\n\nآقای/خانم " + fullName
                        + "\n\nعضویت شما در صندوق با حق عضویت ماهانه "
                        + faDigits(share) + " تومان در تاریخ " + faDigits(j)
                        + " با موفقیت ثبت شد.\n\nبه جمع ما خوش آمدید. 💐♥️";
                new AlertDialog.Builder(this).setTitle("ثبت موفق")
                        .setMessage(welcome)
                        .setNegativeButton("بعداً", (d, w) -> showMembers())
                        .setNeutralButton("ویرایش متن", (d, w) -> editWelcomeSms(fullName, share, joinedDate, m, welcome))
                        .setPositiveButton("ارسال پیامک", (d, w) -> sendWelcomeSms(m, welcome))
                        .show();
            } else toast("ثبت عضو انجام نشد؛ ممکن است کد ملی تکراری باشد.");
        }));
    }


    private void editWelcomeSms(String fullName, long share, String joined, String mobile, String initial) {
        EditText message = new EditText(this);
        message.setText(initial);
        message.setMinLines(6);
        message.setGravity(android.view.Gravity.TOP);
        new AlertDialog.Builder(this).setTitle("ویرایش پیامک خوشامدگویی")
                .setView(message)
                .setNegativeButton("انصراف", null)
                .setPositiveButton("ادامه", (d, w) -> sendWelcomeSms(mobile, message.getText().toString()))
                .show();
    }

    private void sendWelcomeSms(String mobile, String message) {
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_SENDTO,
                android.net.Uri.fromParts("smsto", mobile == null ? "" : mobile, null));
        intent.putExtra("sms_body", message);
        try { startActivity(intent); }
        catch (Exception e) { toast("برنامه پیامک پیدا نشد."); }
    }

    private void showMemberDetails(long memberId) {
        try (Cursor c = db.getMember(memberId)) {
            if (!c.moveToFirst()) { toast("عضو پیدا نشد."); showMembers(); return; }
            String name = c.getString(2) + " " + c.getString(3);
            String nationalId = c.getString(1);
            String mobile = c.getString(4) == null ? "" : c.getString(4);
            String joined = c.getString(5);
            base("پرونده عضو");
            body.addView(text(name, 21, navy, true));
            body.addView(text("کد ملی: " + nationalId + "\nموبایل: " + mobile
                    + "\nتاریخ عضویت: " + joined, 15, ink, false));
        }
        long current = db.getCurrentContribution(memberId,todayPersianDate());
        body.addView(text("سهم ماهانه فعلی", 15, ink, true));
        body.addView(text(money(current) + " تومان", 25, teal, true));
        body.addView(text("سوابق تغییر مبلغ سهم", 18, navy, true));
        try (Cursor h = db.getContributionHistory(memberId)) {
            if (h.getCount() == 0) body.addView(text("برای این عضو مبلغ سهمی ثبت نشده است.", 14, ink, false));
            while (h.moveToNext()) {
                body.addView(text("مبلغ: " + money(h.getLong(1)) + " تومان"
                        + "\nاز تاریخ: " + h.getString(2), 14, ink, false));
            }
        }
        body.addView(button("تغییر مبلغ سهم ماهانه", () -> showChangeContribution(memberId, current)));
        body.addView(button("گزارش عضو", () -> report(memberId,false)));
        body.addView(button("ارسال گزارش با پیامک", () -> report(memberId,true)));
        body.addView(button("بازگشت به اعضا", this::showMembers));
    }

    private void showChangeContribution(long memberId, long current) {
        base("تغییر سهم ماهانه");
        body.addView(text("مبلغ فعلی: " + money(current) + " تومان", 16, navy, true));
        EditText newAmount = field("مبلغ جدید سهم ماهانه به تومان", InputType.TYPE_CLASS_NUMBER);
        EditText effective = field("تاریخ اجرای مبلغ جدید (مثلاً ۱۴۰۵/۱۰/۰۱)", InputType.TYPE_CLASS_TEXT);
        body.addView(text("مبلغ جدید از تاریخ تعیین‌شده معتبر است. سوابق قبلی حذف یا بازنویسی نمی‌شوند.", 14, ink, false));
        body.addView(button("ثبت تغییر مبلغ", () -> {
            long value = amount(newAmount);            String date = toEnglishDigits(effective.getText().toString().trim());
            if (value <= 0) { toast("مبلغ جدید باید بیشتر از صفر باشد."); return; }
            if (!validDate(date)) { toast("تاریخ را به شکل سال/ماه/روز وارد کنید."); return; }
            if (db.addContributionRate(memberId, value, date)) {                toast("مبلغ سهم ماهانه تغییر کرد."); showMemberDetails(memberId);
            } else toast("تغییر ثبت نشد. تاریخ نباید از آخرین تغییر قدیمی‌تر باشد.");
        }));
    }

    private String toEnglishDigits(String s) {
        return s.replace('۰','0').replace('۱','1').replace('۲','2').replace('۳','3')
                .replace('۴','4').replace('۵','5').replace('۶','6').replace('۷','7')
                .replace('۸','8').replace('۹','9').replace('٠','0').replace('١','1')                .replace('٢','2').replace('٣','3').replace('٤','4').replace('٥','5')
                .replace('٦','6').replace('٧','7').replace('٨','8').replace('٩','9');
    }

    private boolean validNationalId(String code) {
        if (code.length() != 10 || code.matches("(\\d)\\1{9}")) return false;
        int sum = 0;
        for (int i = 0; i < 9; i++) sum += (code.charAt(i) - '0') * (10 - i);
        int r = sum % 11, c = code.charAt(9) - '0';
        return (r < 2 && c == r) || (r >= 2 && c == 11 - r);
    }

    private boolean validDate(String date) {
        if(date==null || !date.matches("[0-9]{4}/(0[1-9]|1[0-2])/(0[1-9]|[12][0-9]|3[01])")) return false;
        int year=Integer.parseInt(date.substring(0,4));
        int month=Integer.parseInt(date.substring(5,7));
        int day=Integer.parseInt(date.substring(8,10));
        int max=month<=6?31:month<=11?30:29;
        if(month==12) {
            long span=Math.round((persianYearStart(year+1).getTimeInMillis()
                -persianYearStart(year).getTimeInMillis())/86400000.0);
            if(span>=366) max=30;
        }
        return day<=max;
    }

    private String money(long value) { return faNumber(value); }

    private void toast(String s) { Toast.makeText(this, faDigits(s), Toast.LENGTH_LONG).show(); }

    private MemberSelection memberPicker() { return memberPicker(false,false); }
    private MemberSelection memberPicker(boolean includeInactive) { return memberPicker(includeInactive,false); }
    private MemberSelection memberPicker(boolean includeInactive,boolean mainOnly) {
        MemberSelection selection = new MemberSelection();
        selection.input = new AutoCompleteTextView(this);
        selection.input.setHint("نام یا کد ملی عضو را جستجو و انتخاب کنید");
        selection.input.setThreshold(1);
        selection.input.setTextDirection(View.TEXT_DIRECTION_RTL);
        ArrayList<String> names = new ArrayList<>();
        try (Cursor c = db.getMembers("")) {
            while (c.moveToNext()) {
                if (!includeInactive && c.getInt(5) != 1) continue;
                if(mainOnly && !db.isMainMember(c.getLong(0))) continue;
                String name = c.getString(2) + " " + c.getString(3) + " - " + c.getString(1);
                names.add(name); selection.ids.put(name, c.getLong(0));
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_dropdown_item_1line, names);
        selection.input.setAdapter(adapter); body.addView(selection.input);
        return selection;
    }

    private long amount(EditText e) {
        try {
            long n = Long.parseLong(toEnglishDigits(e.getText().toString().trim()).replace(",", ""));
            return n > 0 ? n : 0;
        } catch (Exception ex) { return 0; }
    }

    private long tomanToRial(long toman) {
        if (toman <= 0 || toman > Long.MAX_VALUE / 10) return 0;
        return toman * 10;
    }

    private long[] savings(long id) {
        long count=0, balance=0;
        try(Cursor c=db.reportTransactions(id)) {
            while(c.moveToNext()) {
                String kind=c.getString(2), category=c.getString(3);
                long value=c.getLong(4);
                if("سهم عضویت ماهانه".equals(category) && "دریافت".equals(kind)) { count++; balance+=value; }
                if("عودت مانده سهام عضویت".equals(category) && "پرداخت".equals(kind)) balance-=value;
            }
        }
        return new long[]{count,Math.max(0,balance/10)};
    }
    private void showLoan() { showLoan(-1); }
    private void showLoan(long preset) { loanForm(preset,-1,0,0,""); }
    private void loanForm(long preset,long editId,long oldPrincipal,int oldCount,String oldDate) {
        base(editId>=0?"ویرایش تسهیلات":"ثبت تسهیلات");
        pendingDocument=null; pendingDocumentName=null;
        pendingLoanRequestForm=null; pendingLoanRequestFormName=null;
        pendingLoanGuaranteeCheck=null; pendingLoanGuaranteeCheckName=null;
        removeLoanRequestForm[0]=false; removeLoanGuaranteeCheck[0]=false;
        body.addView(text("مشخصات تسهیلات", 19, navy, true));
        body.addView(text("انتخاب عضو", 14, ink, true));
        MemberSelection member = memberPicker();
        body.addView(text("انتخاب ضامن از اعضای صندوق",14,ink,true));
        MemberSelection guarantor = memberPicker(false,true);
        guarantor.input.setHint("نام یا کد ملی ضامن را جستجو و انتخاب کنید");
        if(editId>=0) { long g=db.loanGuarantor(editId); if(g>0) selectMember(guarantor,g); }
        EditText principal = field("مبلغ تسهیلات به تومان", InputType.TYPE_CLASS_NUMBER);
        TextView eligibility=text("ابتدا عضو را انتخاب کنید.",16,ink,true);
        body.addView(eligibility);
        member.input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int count,int after) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) {
                long id=member.selectedId();
                if(id<0) { eligibility.setText("عضو را از فهرست انتخاب کنید."); principal.setText(""); return; }
                long[] info=savings(id);
                if(info[0]<6) {
                    eligibility.setText("با توجه به "+faNumber(info[0])+" مرحله واریز سهم ماهانه، نامبرده مشمول دریافت تسهیلات نمی‌باشد.");
                    principal.setText(""); principal.setEnabled(false);
                } else {
                    long cap=info[1]>Long.MAX_VALUE/3?0:info[1]*3;
                    eligibility.setText("تعداد واریز: "+faNumber(info[0])+" | اندوخته: "+faNumber(info[1])+" تومان\nسقف تسهیلات: "+faNumber(cap)+" تومان");
                    principal.setEnabled(true); principal.setText(String.valueOf(cap));
                }
            }
            public void afterTextChanged(Editable e) {}
        });
        if(preset>=0) selectMember(member,preset);
        body.addView(text("تعداد اقساط",14,ink,true));
        Spinner count = new Spinner(this);
        setOptions(count,new String[]{"12","18","24","30","36","40","48"}); body.addView(count);
        EditText date = field("تاریخ پرداخت تسهیلات (سال/ماه/روز)", InputType.TYPE_CLASS_TEXT);
        body.addView(text("درصد کارمزد این تسهیلات", 16, teal, true));
        Spinner feeChoice = new Spinner(this);
        setOptions(feeChoice,new String[]{"۰ درصد","۱ درصد","۲ درصد","۳ درصد","۴ درصد"});
        feeChoice.setSelection(editId>=0?db.loanFee(editId):3);
        body.addView(feeChoice);
        final boolean[] removeLoanDoc={false};
        if(editId>=0) {
            principal.setText(String.valueOf(oldPrincipal/10));
            for(int i=0;i<count.getCount();i++) if(String.valueOf(count.getItemAtPosition(i)).equals(String.valueOf(oldCount))) count.setSelection(i);
            date.setText(oldDate);
            member.input.setEnabled(false);
        }
        body.addView(button("محاسبه اقساط و کارمزد", () -> {
            long p=amount(principal); int n=Integer.parseInt(count.getSelectedItem().toString());
            if(p<=0 || n<=0) { toast("مبلغ و تعداد اقساط را وارد کنید."); return; }
            long fee=java.math.BigInteger.valueOf(p).multiply(java.math.BigInteger.valueOf(feeChoice.getSelectedItemPosition())).divide(java.math.BigInteger.valueOf(100)).longValue();
            long net=p-fee;
            new AlertDialog.Builder(this).setTitle("محاسبه تسهیلات")
                .setMessage("مبلغ تسهیلات: "+faNumber(p)+" تومان\nکارمزد: "+faNumber(fee)+" تومان\nمبلغ خالص پس از کسر کارمزد: "+faNumber(net)+" تومان\nتعداد اقساط: "+faNumber(n)+"\nمبلغ هر قسط (بر مبنای مبلغ اصل): "+faNumber(p/n)+" تومان")
                .setPositiveButton("بستن",null).show();
        }));
        loanRequestFormLabel=text("فرم درخواست تسهیلات: فایلی بارگذاری نشده",14,ink,false);
        loanGuaranteeCheckLabel=text("چک ضمانت: فایلی بارگذاری نشده",14,ink,false);
        if(editId>=0) {
            try(Cursor c=db.document("loan_request_form",editId)) {
                if(c.moveToFirst()) loanRequestFormLabel.setText("فرم درخواست فعلی: "+c.getString(0));
            }
            try(Cursor c=db.document("loan_guarantee_check",editId)) {
                if(c.moveToFirst()) loanGuaranteeCheckLabel.setText("چک ضمانت فعلی: "+c.getString(0));
            }
        }
        body.addView(loanRequestFormLabel);
        body.addView(button("بارگذاری فرم درخواست تسهیلات",()->{removeLoanRequestForm[0]=false;chooseDocument(45);}));
        if(editId>=0) body.addView(button("حذف فرم درخواست تسهیلات",()->{
            pendingLoanRequestForm=null; pendingLoanRequestFormName=null; removeLoanRequestForm[0]=true;
            loanRequestFormLabel.setText("فرم درخواست در زمان ذخیره حذف می‌شود.");
        }));
        body.addView(loanGuaranteeCheckLabel);
        body.addView(button("بارگذاری چک ضمانت",()->{removeLoanGuaranteeCheck[0]=false;chooseDocument(47);}));
        if(editId>=0) body.addView(button("حذف چک ضمانت",()->{
            pendingLoanGuaranteeCheck=null; pendingLoanGuaranteeCheckName=null; removeLoanGuaranteeCheck[0]=true;
            loanGuaranteeCheckLabel.setText("چک ضمانت در زمان ذخیره حذف می‌شود.");
        }));
        body.addView(button("ثبت تسهیلات", () -> {
            long memberId = member.selectedId();
            long guarantorId=guarantor.selectedId();
            if(guarantorId<0) { toast("لطفاً ضامن را از اعضای صندوق انتخاب کنید."); return; }
            if(guarantorId==memberId) { toast("عضو نمی‌تواند ضامن خودش باشد."); return; }
            if(db.guaranteeCount(guarantorId,editId)>=3) { new AlertDialog.Builder(this).setTitle("محدودیت ضمانت").setMessage("این عضو به سقف مجاز ۳ ضمانت فعال رسیده است. لطفاً ضامن دیگری انتخاب کنید.").setPositiveButton("متوجه شدم",null).show(); return; }
            long principalToman = amount(principal);
            long principalRial = tomanToRial(principalToman);
            int installments = Integer.parseInt(count.getSelectedItem().toString()), months = 1;
            String paidAt = toEnglishDigits(date.getText().toString().trim());
            if (memberId < 0) { toast("ابتدا یک عضو را جستجو و انتخاب کنید."); return; }
            long[] info=savings(memberId);
            if(info[0]<6) { toast("با توجه به "+faNumber(info[0])+" مرحله واریز سهم ماهانه، نامبرده مشمول دریافت تسهیلات نمی‌باشد."); return; }
            if(info[1]>Long.MAX_VALUE/3 || principalToman>info[1]*3) { toast("مبلغ تسهیلات از ۳ برابر اندوخته شخص بیشتر است."); return; }
            if (principalRial <= 0) { toast("مبلغ تسهیلات معتبر نیست."); return; }
            if (installments < 1 || installments > 1200 || months < 1 || months > 120) {
                toast("تعداد و فاصله اقساط معتبر نیست."); return;
            }
            if (!validDate(paidAt)) { toast("تاریخ پرداخت را صحیح وارد کنید."); return; }
            if(editId>=0) {
                if(db.editGuaranteedLoan(editId,principalRial,installments,paidAt,feeChoice.getSelectedItemPosition(),pendingDocument!=null,removeLoanDoc[0],pendingDocumentName,pendingDocument,guarantorId)) {
                    try {
                        persistLoanAttachment(editId,"loan_request_form",pendingLoanRequestFormName,pendingLoanRequestForm,removeLoanRequestForm[0]);
                        persistLoanAttachment(editId,"loan_guarantee_check",pendingLoanGuaranteeCheckName,pendingLoanGuaranteeCheck,removeLoanGuaranteeCheck[0]);
                    } catch(Exception ex) { toast("اطلاعات تسهیلات ویرایش شد، اما ذخیره یکی از مدارک ناموفق بود."); return; }
                    pendingDocument=null; pendingDocumentName=null;
                    pendingLoanRequestForm=null; pendingLoanRequestFormName=null;
                    pendingLoanGuaranteeCheck=null; pendingLoanGuaranteeCheckName=null;
                    toast("تسهیلات و مدارک آن ویرایش شد."); showLoans();
                } else loanChangeFailed();
                return;
            }
            long result = db.addGuaranteedLoan(memberId, principalRial, installments, months, paidAt, feeChoice.getSelectedItemPosition(),guarantorId);
            if (result == -2) {
                toast("مبلغ تسهیلات درخواستی بیشتر از موجودی صندوق است. امکان ثبت وجود ندارد.");
                return;
            }
            if (result != -1) {
                try {
                    persistLoanAttachment(result,"loan_request_form",pendingLoanRequestFormName,pendingLoanRequestForm,false);
                    persistLoanAttachment(result,"loan_guarantee_check",pendingLoanGuaranteeCheckName,pendingLoanGuaranteeCheck,false);
                } catch(Exception e) { toast("تسهیلات ثبت شد، اما ذخیره یکی از مدارک ناموفق بود."); return; }
                toast("تسهیلات با موفقیت ثبت شد."); showLoans();
            }
            else toast("ثبت تسهیلات انجام نشد.");
        }));
    }

    private byte[] pendingDocument;
    private String pendingDocumentName;
    private TextView documentLabel;
    private byte[] pendingLoanRequestForm, pendingLoanGuaranteeCheck;
    private String pendingLoanRequestFormName, pendingLoanGuaranteeCheckName;
    private TextView loanRequestFormLabel, loanGuaranteeCheckLabel;
    private final boolean[] removeLoanRequestForm={false}, removeLoanGuaranteeCheck={false};
    private void persistLoanAttachment(long loanId,String type,String filename,byte[] data,boolean remove) {
        if(remove) db.deleteDocument(type,loanId);
        else if(data!=null) {
            if(!db.replaceDocument(type,loanId,filename,data)) throw new IllegalStateException("ذخیره مدرک ناموفق بود");
        }
    }
    private byte[] pendingReceipt;
    private String pendingReceiptName;
    private TextView receiptLabel;
    private long receiptToExport;
    private String documentExportType;
    private void chooseDocument() { chooseDocument(46); }
    private void chooseDocument(int requestCode) {
        android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(android.content.Intent.CATEGORY_OPENABLE); i.setType("*/*"); startActivityForResult(i,requestCode);
    }
    private void chooseReceipt() {
        android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(android.content.Intent.CATEGORY_OPENABLE); i.setType("*/*"); startActivityForResult(i,41);
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data) {
        super.onActivityResult(request,result,data);
        if(request==91) {
            if(result==RESULT_OK && data!=null) {
                try {
                    com.google.android.gms.auth.api.identity.AuthorizationResult authResult =
                        com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data);
                    handleDriveAuthorization(authResult.getAccessToken());
                } catch(Exception e) { backupThenExit=false; toast("تأیید حساب گوگل انجام نشد؛ دوباره تلاش کنید."); }
            } else { backupThenExit=false; toast("اتصال به گوگل لغو شد."); }
            return;
        }
        if(result!=RESULT_OK || data==null || data.getData()==null) { if(request==46) backupThenExit=false; return; }
        android.net.Uri uri=data.getData();
        try {
            if(request==46) {
                int flags=data.getFlags() & (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                getContentResolver().takePersistableUriPermission(uri,flags);
                prefs.edit().putString("offline_backup_tree",uri.toString()).apply();
                toast("مسیر پشتیبان آفلاین ذخیره شد.");
                if(backupThenExit) saveOfflineBackup();
            } else if(request==812) {
                String name="مدرک عضو";
                try(Cursor c=getContentResolver().query(uri,null,null,null,null)) {
                    if(c!=null && c.moveToFirst()) {
                        int k=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        if(k>=0) name=c.getString(k);
                    }
                }
                java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)) {
                    if(in==null) throw new java.io.IOException("فایل قابل خواندن نیست");
                    byte[] buf=new byte[8192]; int n;
                    while((n=in.read(buf))!=-1) {
                        if(out.size()+n>10*1024*1024) throw new java.io.IOException("حجم فایل بیشتر از ۱۰ مگابایت است");
                        out.write(buf,0,n);
                    }
                }
                selectedMemberDocumentName=name;
                selectedMemberDocumentData=out.toByteArray();
                if(memberDocumentLabel!=null) memberDocumentLabel.setText(faDigits("مدرک انتخاب‌شده: "+name));
                toast("مدرک انتخاب شد.");
            } else if(request==41 || request==45 || request==46 || request==47) {
                String name="receipt";
                try(Cursor c=getContentResolver().query(uri,null,null,null,null)) {
                    if(c!=null && c.moveToFirst()) {
                        int k=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        if(k>=0) name=c.getString(k);
                    }
                }
                java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)) {
                    byte[] buf=new byte[8192]; int n;
                    while((n=in.read(buf))!=-1) { if(out.size()+n>1000000) throw new java.io.IOException("حداکثر حجم رسید ۱ مگابایت است"); out.write(buf,0,n); }
                }
                if(request==45) {
                    pendingLoanRequestForm=out.toByteArray(); pendingLoanRequestFormName=name;
                    if(loanRequestFormLabel!=null) loanRequestFormLabel.setText("فرم درخواست انتخاب‌شده: "+name);
                    toast("فرم درخواست تسهیلات انتخاب شد.");
                } else if(request==47) {
                    pendingLoanGuaranteeCheck=out.toByteArray(); pendingLoanGuaranteeCheckName=name;
                    if(loanGuaranteeCheckLabel!=null) loanGuaranteeCheckLabel.setText("چک ضمانت انتخاب شد.");
                    toast("چک ضمانت انتخاب شد.");
                } else if(request==46) {
                    pendingDocument=out.toByteArray(); pendingDocumentName=name;
                    if(documentLabel!=null) documentLabel.setText("پیوست: "+name);
                } else { pendingReceipt=out.toByteArray(); pendingReceiptName=name; if(receiptLabel!=null) receiptLabel.setText("پیوست: "+name); }
            } else if(request==42) {
                try(Cursor c=documentExportType==null ? db.receipt(receiptToExport) : db.document(documentExportType,receiptToExport)) {                    if(!c.moveToFirst()) throw new java.io.IOException("رسید پیدا نشد");
                    try(java.io.OutputStream out=getContentResolver().openOutputStream(uri)) { out.write(c.getBlob(1)); }
                }
                toast("رسید ذخیره شد.");
            } else if(request==44) {
                // Validate the selected backup before asking for final confirmation.
                java.io.File temp=new java.io.File(getCacheDir(),"restore-check.db");
                try(java.io.InputStream in=getContentResolver().openInputStream(uri);
                    java.io.OutputStream out=new java.io.FileOutputStream(temp)) {
                    byte[] buf=new byte[8192]; int n; while((n=in.read(buf))!=-1) out.write(buf,0,n);
                }
                android.database.sqlite.SQLiteDatabase check=android.database.sqlite.SQLiteDatabase.openDatabase(temp.getPath(),null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY);
                try {
                    try(Cursor c=check.rawQuery("PRAGMA integrity_check",null)) {
                        if(!c.moveToFirst() || !"ok".equals(c.getString(0))) throw new java.io.IOException("فایل معتبر نیست");
                    }
                    try(Cursor c=check.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('members','loans','transactions')",null)) {
                        if(c.getCount()!=3) throw new java.io.IOException("نسخه پشتیبان معتبر نیست");
                    }
                    if(check.getVersion()>5 || check.getVersion()<1) throw new java.io.IOException("نسخه برنامه سازگار نیست");
                } finally { check.close(); }
                new AlertDialog.Builder(this).setTitle("تأیید نهایی بازیابی")
                    .setMessage("فایل معتبر است. اطلاعات فعلی با اطلاعات این نسخه جایگزین می‌شود. ادامه می‌دهید؟")
                    .setNegativeButton("انصراف",(d,w)->temp.delete())
                    .setPositiveButton("بازیابی",(d,w)->{
                        try { restoreCheckedBackup(temp); }
                        catch(Exception ex) { toast("خطای بازیابی: "+ex.getMessage()); }
                    }).show();
            } else if(request==43) {
                // Close SQLite before copying so committed changes are checkpointed.
                db.close();
                try(java.io.InputStream in=new java.io.FileInputStream(getDatabasePath(fundFile()));
                    java.io.OutputStream out=getContentResolver().openOutputStream(uri)) {
                    if(out==null) throw new java.io.IOException("امکان نوشتن فایل وجود ندارد");
                    byte[] buf=new byte[8192]; int n; while((n=in.read(buf))!=-1) out.write(buf,0,n);
                } finally { db=new DatabaseHelper(this,fundFile()); }
                toast("نسخه پشتیبان ذخیره شد.");
            }
        } catch(Exception e) { toast("خطا: "+e.getMessage()); }
    }
    private void restoreCheckedBackup(java.io.File temp) throws Exception {
        db.close();
        java.io.File target=getDatabasePath(fundFile());
        java.io.File old=new java.io.File(target.getPath()+".previous");
        boolean moved=false;
        try {
            if(old.exists() && !old.delete()) throw new java.io.IOException("خطا در نگهداری نسخه قبلی");
            if(target.exists()) {
                if(!target.renameTo(old)) throw new java.io.IOException("خطا در نگهداری نسخه قبلی");
                moved=true;
            }
            try(java.io.InputStream in=new java.io.FileInputStream(temp);
                java.io.OutputStream out=new java.io.FileOutputStream(target)) {
                byte[] buf=new byte[8192]; int n; while((n=in.read(buf))!=-1) out.write(buf,0,n);
            } catch(Exception ex) {
                target.delete(); if(moved) old.renameTo(target); throw ex;
            }
            temp.delete();
        } finally { db=new DatabaseHelper(this,fundFile()); }
        toast("بازیابی انجام شد."); showDashboard();
    }
    private void exportReceipt(long id,String name) {
        receiptToExport=id; documentExportType=null;
        android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(android.content.Intent.CATEGORY_OPENABLE); i.setType("application/octet-stream");
        i.putExtra(android.content.Intent.EXTRA_TITLE,name); startActivityForResult(i,42);
    }
    private void exportDocument(String type,long id,String name) {
        receiptToExport=id; documentExportType=type;
        android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(android.content.Intent.CATEGORY_OPENABLE); i.setType("application/octet-stream");
        i.putExtra(android.content.Intent.EXTRA_TITLE,name); startActivityForResult(i,42);
    }
    private void documentButton(String type,long id) {
        try(Cursor c=db.document(type,id)) {
            if(c.moveToFirst()) {
                String name=c.getString(0);
                body.addView(button("دریافت درخواست: "+name,()->exportDocument(type,id,name)));
            }
        }
    }
    private void showBackup() {
        base("پشتیبان‌گیری و بازیابی");
        body.addView(text("پشتیبان آفلاین",20,navy,true));
        body.addView(text("ذخیره در حافظه گوشی یا کارت حافظه، بدون نیاز به اینترنت.",15,ink,false));
        body.addView(button("انتخاب مسیر پیش‌فرض پشتیبان آفلاین",this::chooseBackupFolder));
        body.addView(button("ذخیره پشتیبان آفلاین",this::saveOfflineBackup));
        body.addView(button("بازیابی پشتیبان آفلاین",this::restoreBackup));
        body.addView(text("پشتیبان آنلاین",20,navy,true));
        body.addView(text("با حساب گوگل خود وارد شوید تا نسخه پشتیبان مستقیماً در Google Drive ذخیره یا از آن بازیابی شود.",15,ink,false));
        body.addView(button("ذخیره پشتیبان در Google Drive",()->authorizeDrive(false)));
        body.addView(button("بازیابی از Google Drive",()->restoreDriveBackup()));
    }
    private void restoreBackup() {
        new AlertDialog.Builder(this).setTitle("بازیابی نسخه پشتیبان")
          .setMessage("بازیابی جایگزین اطلاعات فعلی می‌شود. ابتدا از اطلاعات فعلی پشتیبان بگیرید.")
          .setNegativeButton("انصراف",null).setPositiveButton("انتخاب فایل",(d,w)->{
              android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
              i.addCategory(android.content.Intent.CATEGORY_OPENABLE); i.setType("*/*"); startActivityForResult(i,44);
          }).show();
    }
    private void chooseBackupFolder() {
        try {
            android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION | android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | android.content.Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            startActivityForResult(i,46);
        } catch(Exception e) { toast("انتخاب پوشه ممکن نیست."); }
    }
    private void saveOfflineBackup() {
        String saved=prefs.getString("offline_backup_tree","");
        if(saved.isEmpty()) { toast("ابتدا مسیر پیش‌فرض پشتیبان را انتخاب کنید."); chooseBackupFolder(); return; }
        try {
            android.net.Uri tree=android.net.Uri.parse(saved);
            String stamp=new java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS",java.util.Locale.US).format(new java.util.Date());
            android.net.Uri parent=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,android.provider.DocumentsContract.getTreeDocumentId(tree));
            android.net.Uri file=android.provider.DocumentsContract.createDocument(getContentResolver(),parent,"application/octet-stream","sandogh-backup-"+stamp+".db");
            if(file==null) throw new java.io.IOException("ایجاد فایل ممکن نیست");
            try {
                db.close();
                try(java.io.InputStream in=new java.io.FileInputStream(getDatabasePath(fundFile()));
                    java.io.OutputStream out=getContentResolver().openOutputStream(file)) {
                    if(out==null) throw new java.io.IOException("نوشتن فایل ممکن نیست");
                    byte[] buf=new byte[8192]; int n; while((n=in.read(buf))!=-1) out.write(buf,0,n);
                } finally { db=new DatabaseHelper(this,fundFile()); }
            } catch(Exception e) {
                try { android.provider.DocumentsContract.deleteDocument(getContentResolver(),file); } catch(Exception ignored) {}
                throw e;
            }
            toast("پشتیبان آفلاین با موفقیت ذخیره شد.");
            finishAfterBackup();
        } catch(Exception e) { toast("ذخیره پشتیبان ناموفق بود؛ مسیر را بررسی کنید."); }
    }

    // Google Drive cloud backup uses the Android OAuth authorization flow.
    private static final int DRIVE_AUTH_REQUEST = 91;
    private boolean driveRestorePending = false;

    private void authorizeDrive(boolean restore) {
        driveRestorePending = restore;
        try {
            java.util.List<com.google.android.gms.common.api.Scope> scopes =
                java.util.Collections.singletonList(new com.google.android.gms.common.api.Scope("https://www.googleapis.com/auth/drive.file"));
            com.google.android.gms.auth.api.identity.AuthorizationRequest request =
                com.google.android.gms.auth.api.identity.AuthorizationRequest.builder()
                    .setRequestedScopes(scopes).build();
            com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(this)
                .authorize(request)
                .addOnSuccessListener(auth -> {
                    if(auth.hasResolution()) {
                        try {
                            startIntentSenderForResult(auth.getPendingIntent().getIntentSender(),
                                DRIVE_AUTH_REQUEST, null, 0, 0, 0);
                        } catch(Exception e) { backupThenExit=false; toast("باز کردن صفحه تأیید گوگل ممکن نشد."); }
                    } else handleDriveAuthorization(auth.getAccessToken());
                })
                .addOnFailureListener(e -> { backupThenExit=false; toast("دریافت مجوز Google Drive ناموفق بود؛ اینترنت و حساب گوگل را بررسی کنید."); });
        } catch(Exception e) { backupThenExit=false; toast("شروع اتصال به Google Drive ممکن نشد."); }
    }

    private void handleDriveAuthorization(String accessToken) {
        if(accessToken==null || accessToken.trim().isEmpty()) {
            backupThenExit=false; toast("گوگل مجوز دسترسی به Drive را صادر نکرد.");
            return;
        }
        if(driveRestorePending) downloadLatestDriveBackup(accessToken);
        else uploadDriveBackup(accessToken);
    }

    private void uploadDriveBackup(String token) {
        toast("در حال آماده‌سازی نسخه پشتیبان...");
        java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
            java.io.File snapshot = new java.io.File(getCacheDir(),"sandogh-drive-backup.db");
            try {
                db.close();
                try(java.io.InputStream in=new java.io.FileInputStream(getDatabasePath(fundFile()));
                    java.io.OutputStream out=new java.io.FileOutputStream(snapshot)) {
                    byte[] buffer=new byte[8192]; int count;
                    while((count=in.read(buffer))!=-1) out.write(buffer,0,count);
                } finally { db=new DatabaseHelper(this,fundFile()); }
                String boundary="sandogh_"+java.util.UUID.randomUUID().toString().replace("-","");
                java.net.HttpURLConnection connection=(java.net.HttpURLConnection)
                    new java.net.URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name").openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000); connection.setReadTimeout(60000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Authorization","Bearer "+token);
                connection.setRequestProperty("Content-Type","multipart/related; boundary="+boundary);
                String stamp=new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",java.util.Locale.US).format(new java.util.Date());
                String metadata="{\"name\":\"sandogh-backup-"+stamp+".db\",\"mimeType\":\"application/octet-stream\",\"appProperties\":{\"sandoghBackup\":\"true\"}}";
                try(java.io.DataOutputStream out=new java.io.DataOutputStream(connection.getOutputStream());
                    java.io.InputStream in=new java.io.FileInputStream(snapshot)) {
                    out.writeBytes("--"+boundary+"\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n");
                    out.write(metadata.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    out.writeBytes("\r\n--"+boundary+"\r\nContent-Type: application/octet-stream\r\n\r\n");
                    byte[] buffer=new byte[8192]; int count;
                    while((count=in.read(buffer))!=-1) out.write(buffer,0,count);
                    out.writeBytes("\r\n--"+boundary+"--\r\n");
                }
                int status=connection.getResponseCode();
                java.io.InputStream response=status>=200 && status<300 ? connection.getInputStream() : connection.getErrorStream();
                String responseText="";
                if(response!=null) try(java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()) {
                    byte[] b=new byte[4096]; int n; while((n=response.read(b))!=-1) bytes.write(b,0,n);
                    responseText=new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
                }
                connection.disconnect();
                if(status<200 || status>=300) throw new java.io.IOException("HTTP "+status+" "+responseText);
                org.json.JSONObject created=new org.json.JSONObject(responseText);
                String id=created.optString("id","");
                if(id.isEmpty()) throw new java.io.IOException("شناسه فایل از گوگل دریافت نشد");
                prefs.edit().putString("drive_last_backup_id",id).putString("drive_last_backup_name",created.optString("name","")).apply();
                runOnUiThread(() -> { toast("پشتیبان با موفقیت در Google Drive ذخیره شد."); finishAfterBackup(); });
            } catch(Exception e) {
                runOnUiThread(() -> { backupThenExit=false; toast("ذخیره در Google Drive ناموفق بود؛ اینترنت و دسترسی حساب را بررسی کنید."); });
            } finally { snapshot.delete(); }
        });
    }

    private void restoreDriveBackup() {
        new AlertDialog.Builder(this).setTitle("بازیابی از Google Drive")
            .setMessage("برای بازیابی، آخرین نسخه پشتیبان صندوق از Google Drive دریافت می‌شود و پس از بررسی، پیش از جایگزینی اطلاعات تأیید نهایی می‌گیرید.")
            .setNegativeButton("انصراف",null)
            .setPositiveButton("ادامه", (d,w) -> authorizeDrive(true)).show();
    }

    private void downloadLatestDriveBackup(String token) {
        toast("در حال جستجوی پشتیبان در Google Drive...");
        java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
            java.io.File temp=new java.io.File(getCacheDir(),"drive-restore-check.db");
            try {
                String query="appProperties has { key='sandoghBackup' and value='true' } and trashed=false";
                String url="https://www.googleapis.com/drive/v3/files?q="+
                    java.net.URLEncoder.encode(query,"UTF-8")+
                    "&orderBy=createdTime%20desc&pageSize=1&fields=files(id,name,createdTime)";
                java.net.HttpURLConnection list=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
                list.setRequestProperty("Authorization","Bearer "+token);
                list.setConnectTimeout(20000); list.setReadTimeout(30000);
                int listStatus=list.getResponseCode();
                if(listStatus<200 || listStatus>=300) throw new java.io.IOException("جستجوی فایل ناموفق بود");
                String json;
                try(java.io.InputStream in=list.getInputStream(); java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()) {
                    byte[] b=new byte[4096]; int n; while((n=in.read(b))!=-1) bytes.write(b,0,n);
                    json=new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
                } finally { list.disconnect(); }
                org.json.JSONArray files=new org.json.JSONObject(json).optJSONArray("files");
                if(files==null || files.length()==0) throw new java.io.FileNotFoundException("هیچ نسخه پشتیبانی در Drive پیدا نشد");
                String fileId=files.getJSONObject(0).getString("id");
                java.net.HttpURLConnection download=(java.net.HttpURLConnection)new java.net.URL(
                    "https://www.googleapis.com/drive/v3/files/"+fileId+"?alt=media").openConnection();
                download.setRequestProperty("Authorization","Bearer "+token);
                download.setConnectTimeout(20000); download.setReadTimeout(60000);
                int status=download.getResponseCode();
                if(status<200 || status>=300) throw new java.io.IOException("دریافت فایل ناموفق بود");
                try(java.io.InputStream in=download.getInputStream(); java.io.OutputStream out=new java.io.FileOutputStream(temp)) {
                    byte[] b=new byte[8192]; int n; long total=0;
                    while((n=in.read(b))!=-1) {
                        total+=n; if(total>100L*1024L*1024L) throw new java.io.IOException("حجم پشتیبان بیش از حد مجاز است");
                        out.write(b,0,n);
                    }
                } finally { download.disconnect(); }
                validateAndConfirmDriveRestore(temp);
            } catch(java.io.FileNotFoundException e) {
                runOnUiThread(() -> toast("هنوز نسخه پشتیبانی برای این حساب Google Drive پیدا نشد."));
                temp.delete();
            } catch(Exception e) {
                runOnUiThread(() -> toast("بازیابی از Google Drive ناموفق بود؛ اتصال و مجوز حساب را بررسی کنید."));
                temp.delete();
            }
        });
    }

    private void validateAndConfirmDriveRestore(java.io.File temp) throws Exception {
        android.database.sqlite.SQLiteDatabase check=android.database.sqlite.SQLiteDatabase.openDatabase(
            temp.getPath(),null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY);
        try {
            try(Cursor c=check.rawQuery("PRAGMA integrity_check",null)) {
                if(!c.moveToFirst() || !"ok".equals(c.getString(0))) throw new java.io.IOException("فایل پشتیبان معتبر نیست");
            }
            try(Cursor c=check.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('members','loans','transactions')",null)) {
                if(c.getCount()!=3) throw new java.io.IOException("ساختار فایل پشتیبان معتبر نیست");
            }
            if(check.getVersion()>7 || check.getVersion()<1) throw new java.io.IOException("نسخه پشتیبان با برنامه سازگار نیست");
        } finally { check.close(); }
        runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("تأیید نهایی بازیابی")
            .setMessage("نسخه پشتیبان دریافت و بررسی شد. اطلاعات فعلی با این نسخه جایگزین می‌شود. ادامه می‌دهید؟")
            .setNegativeButton("انصراف",(d,w)->temp.delete())
            .setPositiveButton("بازیابی",(d,w)->{
                try { restoreCheckedBackup(temp); }
                catch(Exception ex) { toast("خطای بازیابی: "+ex.getMessage()); }
            }).show());
    }

    private void backup(boolean online) {
        android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(android.content.Intent.CATEGORY_OPENABLE); i.setType("application/octet-stream");
        i.putExtra(android.content.Intent.EXTRA_TITLE,online?"sandogh-online-backup.db":"sandogh-offline-backup.db");
        if(online) toast("در پنجره بعد، Google Drive یا فضای ابری را انتخاب کنید؛ اگر نمایش داده نشد، ابتدا برنامه آن را نصب و وارد حساب شوید.");
        else toast("در پنجره بعد، حافظه گوشی را انتخاب کنید.");
        startActivityForResult(i,43);
    }
    private void showTransaction() { showTransaction(-1, false); }
    private void showTransaction(long preset, boolean withdrawal) { transactionForm(preset,withdrawal,-1); }
    private void transactionForm(long preset, boolean withdrawal,long editId) {
        pendingReceipt=null; pendingReceiptName=null;
        final boolean[] removeReceipt={false};
        base(editId>=0?"ویرایش تراکنش":preset>=0 ? (withdrawal?"ثبت برداشت از سپرده":"ثبت واریز به سپرده") : "ثبت تراکنش");
        body.addView(text(preset>=0 ? (withdrawal?"برداشت از سپرده عضو":"واریز سهم عضویت ماهانه") : "ثبت دریافت یا پرداخت", 19, navy, true));
        body.addView(text("انتخاب عضو", 14, ink, true));
        MemberSelection member = memberPicker();
        Spinner kind = new Spinner(this);
        String[] kinds = {"دریافت", "پرداخت"};
        ArrayAdapter<String> ka = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, kinds);
        ka.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        kind.setAdapter(ka); body.addView(kind); if(withdrawal) kind.setSelection(1);
        Spinner category = new Spinner(this);
        String[] categories = {"سهم عضویت ماهانه", "پرداخت قسط تسهیلات",
                "تسویه حساب کامل با عضو", "عودت مانده اندوخته عضو", "سایر موارد"};
        ArrayAdapter<String> ca = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, categories);
        ca.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        category.setAdapter(ca); body.addView(category); if(withdrawal) category.setSelection(3);
        // Preset selections remain editable.
        if(preset>=0) selectMember(member,preset);
        EditText value = field("مبلغ به تومان", InputType.TYPE_CLASS_NUMBER);
        TextView suggestion=text("عضو و بابت تراکنش را انتخاب کنید.",15,ink,true);
        body.addView(suggestion);
        Runnable suggest=()->{
            long id=member.selectedId();
            if(id<0) { suggestion.setText("عضو را از فهرست انتخاب کنید."); value.setText(""); return; }
            int cat=category.getSelectedItemPosition();
            long proposed=0;
            String detail="";
            if(kind.getSelectedItemPosition()!=0) {
                suggestion.setText("برای پیشنهاد خودکار، حالت دریافت را انتخاب کنید."); value.setText(""); return;
            }
            if(cat==0) {
                try(Cursor rates=db.getContributionHistory(id)) { while(rates.moveToNext()) proposed=rates.getLong(1); }
                detail="سهم عضویت ماهانه اولیه: "+money(proposed)+" تومان";
            } else if(cat==1 || cat==2) {
                long principal=0, paid=0, first=0;
                try(Cursor c=db.reportLoans(id)) {
                    while(c.moveToNext()) {
                        long p=c.getLong(2); int n=c.getInt(3);
                        if(!"ACTIVE".equals(c.getString(5)) || n<=0) continue;
                        if(first==0) first=p/n+(p%n>0?1:0);
                        principal+=p;
                    }
                }
                try(Cursor c=db.reportTransactions(id)) {
                    while(c.moveToNext()) if("دریافت".equals(c.getString(2)) && "پرداخت قسط تسهیلات".equals(c.getString(3))) paid+=c.getLong(4);
                }
                long debt=Math.max(0,principal-paid);
                if(cat==1) {
                    proposed=Math.min(first,debt)/10;
                    detail="قسط پیشنهادی بر مبنای اصل تسهیلات: "+money(proposed)+" تومان";
                } else {
                    long saved=savings(id)[1];
                    long net=debt/10-saved;
                    proposed=Math.abs(net);
                    detail="بدهی: "+money(debt/10)+" | اندوخته: "+money(saved)+" تومان\\n"+
                        (net>0?"مانده به نفع صندوق: "+money(net):net<0?"مانده به نفع عضو: "+money(-net):"حساب بدون مانده")+" تومان";
                }
            } else if(cat==3) {
                proposed=savings(id)[1];
                detail="مانده اندوخته عضو: "+money(proposed)+" تومان";
            } else { suggestion.setText(""); return; }
            suggestion.setText(detail);
            value.setText(proposed>0?String.valueOf(proposed):"");
        };
        member.input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int count,int after) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) { suggest.run(); }
            public void afterTextChanged(Editable e) {}
        });
        android.widget.AdapterView.OnItemSelectedListener update=new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long row) { suggest.run(); }
            public void onNothingSelected(android.widget.AdapterView<?> p) {}
        };
        kind.setOnItemSelectedListener(update); category.setOnItemSelectedListener(update);
        suggest.run();
        EditText date = field("تاریخ تراکنش (سال/ماه/روز)", InputType.TYPE_CLASS_TEXT);
        EditText tracking = field("کد / شماره پیگیری (اختیاری)", InputType.TYPE_CLASS_TEXT);
        EditText note = field("توضیحات (اختیاری)", InputType.TYPE_CLASS_TEXT);
        receiptLabel=text("رسیدی انتخاب نشده",14,ink,false); body.addView(receiptLabel);
        if(editId>=0) {
            try(Cursor c=db.transactionForEdit(editId)) {
                if(!c.moveToFirst()){toast("تراکنش پیدا نشد.");showTransactions();return;}
                selectMember(member,c.getLong(0));
                kind.setSelection("پرداخت".equals(c.getString(1))?1:0);
                String cat=c.getString(2); int ix=0;
                for(int i=0;i<categories.length;i++) if(categories[i].equals(cat)) ix=i;
                if("تسویه کامل حساب عضو".equals(cat)) ix=2;
                if("عودت مانده سهام عضویت".equals(cat)) ix=3;
                category.setSelection(ix); date.setText(c.getString(4)); note.setText(c.getString(5)); tracking.setText(c.getString(6));
                final long original=c.getLong(3)/10;
                value.post(()->value.setText(String.valueOf(original)));
            }
            try(Cursor c=db.receipt(editId)) { if(c.moveToFirst()) receiptLabel.setText("رسید فعلی: "+c.getString(0)); }
            body.addView(button("حذف رسید فعلی",()->{
                pendingReceipt=null; pendingReceiptName=null; removeReceipt[0]=true;
                receiptLabel.setText("رسید در زمان ذخیره حذف می‌شود.");
            }));
        }
        body.addView(button("انتخاب یا جایگزینی رسید پرداخت",()->{removeReceipt[0]=false;chooseReceipt();}));
        body.addView(button("ذخیره تراکنش", () -> {
            long memberId = member.selectedId();
            long rial = tomanToRial(amount(value));
            String happenedAt = toEnglishDigits(date.getText().toString().trim());
            String description = note.getText().toString().trim();
            String trackingCode = tracking.getText().toString().trim();
            if (memberId < 0) { toast("ابتدا عضو را انتخاب کنید."); return; }
            if (rial <= 0) { toast("مبلغ تراکنش معتبر نیست."); return; }
            if (!validDate(happenedAt)) { toast("تاریخ تراکنش را صحیح وارد کنید."); return; }
            if(editId>=0) {
                String cat=category.getSelectedItemPosition()==2?"تسویه کامل حساب عضو":category.getSelectedItemPosition()==3?"عودت مانده سهام عضویت":category.getSelectedItem().toString();
                if(db.editTransaction(editId,memberId,kind.getSelectedItem().toString(),cat,rial,happenedAt,description,false,pendingReceipt!=null,removeReceipt[0],pendingReceiptName,pendingReceipt,trackingCode)) {
                    pendingReceipt=null; pendingReceiptName=null; toast("تراکنش و رسید ویرایش شد."); showTransactions();
                } else toast("ویرایش انجام نشد.");
                return;
            }
            long result = db.addTransaction(memberId, kind.getSelectedItem().toString(),
                    (category.getSelectedItemPosition()==2?"تسویه کامل حساب عضو":category.getSelectedItemPosition()==3?"عودت مانده سهام عضویت":category.getSelectedItem().toString()), rial, happenedAt, description, trackingCode);
            if (result != -1) {
                if(pendingReceipt!=null) {
                    try { db.saveReceipt(result,pendingReceiptName,pendingReceipt); }
                    catch(Exception ex) { toast("تراکنش ثبت شد ولی ذخیره رسید ناموفق بود."); return; }
                }
                toast("تراکنش با موفقیت ثبت شد.");
                showTransaction(-1, false);
            }
            else toast("ثبت تراکنش انجام نشد.");
        }));
    }


    private void loanChangeFailed() {
        new AlertDialog.Builder(this).setTitle("امکان تغییر نیست")
            .setMessage("اگر برای این عضو پرداخت قسط ثبت شده باشد، ویرایش یا حذف تسهیلات برای جلوگیری از تغییر ناخواسته محاسبات مجاز نیست. در غیر این صورت اطلاعات را بررسی کنید.")
            .setPositiveButton("بستن",null).show();
    }
    private void confirmDeleteLoan(long id,String name) {
        new AlertDialog.Builder(this).setTitle("حذف تسهیلات")
            .setMessage("تسهیلات "+name+" و پیوست آن حذف شود؟ این عملیات قابل بازگشت نیست.")
            .setNegativeButton("انصراف",null).setPositiveButton("حذف", (d,w) -> {
                if(db.changeLoan(id,0,0,"",true)) { toast("تسهیلات حذف شد."); showLoans(); }
                else loanChangeFailed();
            }).show();
    }
    private void editLoanRecord(long id,String name,long principal,int count,String date) {
        long member=db.loanMember(id);
        if(member<0) { toast("عضو تسهیلات پیدا نشد."); return; }
        loanForm(member,id,principal,count,date);
    }

    private int loanListFilter=0;
    private void showLoans() {
        base("فهرست تسهیلات");
        body.addView(text("دسته‌بندی تسهیلات",16,ink,true));
        Spinner category=new Spinner(this);
        setOptions(category,new String[]{"همه تسهیلات","تسهیلات قرض‌الحسنه","وام‌های اضطراری / انتقال امتیاز"});
        category.setSelection(loanListFilter);
        body.addView(category);
        category.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id) {
                if(pos!=loanListFilter){loanListFilter=pos;showLoans();}
            }
            public void onNothingSelected(android.widget.AdapterView<?> p){}
        });
        boolean found=false;
        if(loanListFilter!=2) {
            body.addView(text("تسهیلات قرض‌الحسنه",18,navy,true));
            try (Cursor c = db.getLoans()) {
                while (c.moveToNext()) {
                    found=true;
                    String item = c.getString(1) + " " + c.getString(2)
                            + "\nمبلغ: " + money(c.getLong(3) / 10) + " تومان"
                            + "\nتعداد اقساط: " + c.getInt(4)
                            + "\nکارمزد ثبت‌شده: " + c.getDouble(7) + "٪"
                            + "\nتاریخ پرداخت: " + c.getString(5)
                            + "\nوضعیت: " + c.getString(6);
                    TextView view = text(item, 15, ink, true); view.setBackgroundColor(Color.WHITE);
                    view.setPadding(16, 18, 16, 18);
                    final long loanId=c.getLong(0), principal=c.getLong(3);
                    final int count=c.getInt(4);
                    final String date=c.getString(5), name=c.getString(1)+" "+c.getString(2);
                    LinearLayout row=new LinearLayout(this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.addView(view,new LinearLayout.LayoutParams(0,-2,1));
                    TextView more=text("⋮",26,navy,true);
                    more.setGravity(Gravity.CENTER); more.setContentDescription("گزینه‌های تسهیلات "+name);
                    more.setBackgroundColor(Color.WHITE);
                    row.addView(more,new LinearLayout.LayoutParams(dp(52),-1));
                    more.setOnClickListener(v -> {
                        android.widget.PopupMenu menu=new android.widget.PopupMenu(this,more);
                        menu.getMenu().add("ویرایش تسهیلات");
                        menu.getMenu().add("حذف تسهیلات");
                        menu.setOnMenuItemClickListener(mi -> {
                            if(mi.getTitle().toString().equals("ویرایش تسهیلات")) editLoanRecord(loanId,name,principal,count,date);
                            else confirmDeleteLoan(loanId,name);
                            return true;
                        });
                        menu.show();
                    });
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
                    lp.setMargins(0,dp(8),0,dp(8)); body.addView(row,lp);
                    documentButton("loan",loanId);
                }
            }
        }
        if(loanListFilter!=1) {
            body.addView(text("وام‌های اضطراری / انتقال امتیاز",18,navy,true));
            long emergencyCount=0, emergencyTotal=0;
            try(Cursor c=db.emergencyRecords()) {
                while(c.moveToNext()) {
                    found=true; emergencyCount++; emergencyTotal+=c.getLong(1);
                    String item=c.getString(0)+"\nمبلغ: "+money(c.getLong(1))+" تومان"
                        +"\nتاریخ: "+c.getString(2)
                        +"\nیادداشت: "+(c.getString(3)==null?"":c.getString(3));
                    long emergencyId=c.getLong(4);
                    String emergencyRecipient=c.getString(0);
                    TextView view=text(item,15,ink,true);
                    view.setBackground(panel(Color.WHITE,12));
                    view.setPadding(dp(14),dp(12),dp(14),dp(12));
                    LinearLayout row=new LinearLayout(this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.addView(view,new LinearLayout.LayoutParams(0,-2,1));
                    TextView more=text("⋮",26,navy,true);
                    more.setGravity(Gravity.CENTER);
                    more.setContentDescription("گزینه‌های وام اضطراری");
                    more.setBackgroundColor(Color.WHITE);
                    row.addView(more,new LinearLayout.LayoutParams(dp(52),-1));
                    more.setOnClickListener(v->showEmergencyRecordMenu(more,emergencyId,emergencyRecipient));
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
                    lp.setMargins(0,dp(5),0,dp(5)); body.addView(row,lp);
                    documentButton("emergency",emergencyId);
                }
            }
            body.addView(text("تعداد سوابق اضطراری: "+faNumber(emergencyCount)
                +" | جمع مبلغ: "+money(emergencyTotal)+" تومان",16,navy,true));
            body.addView(button("چاپ گزارش وام‌های اضطراری",this::printEmergency));
        }
        if(!found) body.addView(text("در این دسته هنوز موردی ثبت نشده است.",15,ink,false));
        if(loanListFilter!=2) {
            body.addView(button("چاپ گزارش تسهیلات",this::printLoans));
            body.addView(button("＋ ثبت تسهیلات جدید", this::showLoan));
        }
    }

    private void printLoans() {
        StringBuilder out=new StringBuilder("صندوق مهر و همبستگی قشم\nگزارش تسهیلات قرض‌الحسنه\n\n");
        long count=0,total=0;
        try(Cursor c=db.getLoans()) {
            while(c.moveToNext()) {
                count++; total+=c.getLong(3)/10;
                out.append(c.getString(1)).append(" ").append(c.getString(2))
                    .append("\nمبلغ: ").append(money(c.getLong(3)/10)).append(" تومان")
                    .append(" | اقساط: ").append(faNumber(c.getInt(4)))
                    .append(" | کارمزد: ").append(faDigits(String.valueOf(c.getDouble(7)))).append("٪")
                    .append("\nتاریخ: ").append(c.getString(5))
                    .append(" | وضعیت: ").append(c.getString(6)).append("\n\n");
            }
        }
        out.append("تعداد تسهیلات: ").append(faNumber(count))
            .append(" | جمع مبلغ: ").append(money(total)).append(" تومان");
        android.print.PrintManager pm=(android.print.PrintManager)getSystemService(PRINT_SERVICE);
        android.webkit.WebView web=new android.webkit.WebView(this);
        web.setWebViewClient(new android.webkit.WebViewClient(){
            @Override public void onPageFinished(android.webkit.WebView view,String url) {
                pm.print("گزارش تسهیلات",view.createPrintDocumentAdapter("گزارش تسهیلات"),null);
            }
        });
        String html="<html dir='rtl'><meta charset='UTF-8'><body style='font-family:sans-serif;white-space:pre-wrap;line-height:1.8'>"
            +android.text.TextUtils.htmlEncode(out.toString())+"</body></html>";
        web.loadDataWithBaseURL(null,html,"text/html","UTF-8",null);
    }

    private EditText reportFrom, reportTo;
    private Spinner reportCategory;
    private void showReports() {
        base("گزارش صندوق");
        body.addView(text("برای گزارش کلی، عضو را انتخاب نکنید.",15,ink,false));
        MemberSelection member=memberPicker(true);
        reportFrom=field("تاریخ از (اختیاری)",InputType.TYPE_CLASS_TEXT);
        reportTo=field("تاریخ تا (اختیاری)",InputType.TYPE_CLASS_TEXT);
        reportCategory=new Spinner(this);
        setOptions(reportCategory,new String[]{"همه موارد","سهم عضویت ماهانه","پرداخت قسط تسهیلات","تسویه کامل حساب عضو","عودت مانده سهام عضویت","سایر موارد"});
        body.addView(reportCategory);
        body.addView(button("ارسال آمار کلی صندوق با پیامک", this::smsFundSummary));
        body.addView(button("چاپ آمار کلی صندوق",()->printSummary()));
        body.addView(button("گزارش ضمانت‌ها",()->showGuarantees()));
        body.addView(button("گزارش کلی",()->report(-1,false)));
        body.addView(button("گزارش عضو",()->{
            long id=member.selectedId(); if(id<0) toast("عضو را انتخاب کنید."); else report(id,false);
        }));
        body.addView(button("ارسال گزارش عضو با پیامک",()->{
            long id=member.selectedId(); if(id<0) toast("عضو را انتخاب کنید."); else report(id,true);
        }));
    }
    private void showGuarantees() {
        base("گزارش ضمانت‌ها");
        body.addView(text("عضو ضامن را انتخاب کنید",16,ink,true));
        MemberSelection g=memberPicker(true);
        body.addView(button("نمایش گزارش ضمانت",()->{
            long id=g.selectedId();
            if(id<0) { toast("ضامن را از فهرست انتخاب کنید."); return; }
            int active=0, settled=0, other=0;
            StringBuilder details=new StringBuilder();
            try(Cursor c=db.guaranteeReport(id)) {
                while(c.moveToNext()) {
                    String status=c.getString(3);
                    boolean open="ACTIVE".equals(status), closed="SETTLED".equals(status);
                    if(open) active++; else if(closed) settled++; else other++;
                    details.append("\n").append(c.getString(0)).append(" ").append(c.getString(1))
                        .append(" | کد ملی: ").append(c.getString(2)).append(" | ")
                        .append(open?"فعال":closed?"تسویه‌شده":status).append(" | ").append(c.getString(4)).append("\n");
                }
            }
            String name=g.input.getText().toString();
            new AlertDialog.Builder(this).setTitle("گزارش ضمانت‌ها")
                .setMessage(name+"\nکل ضمانت‌ها: "+faNumber(active+settled+other)+"\nفعال: "+faNumber(active)+"\nتسویه‌شده: "+faNumber(settled)+"\nظرفیت باقی‌مانده: "+faNumber(Math.max(0,3-active))+"\n"+details.toString())
                .setPositiveButton("بستن",null).show();
        }));
    }
    private String faDigits(long n) { return faDigits(Long.toString(n)); }
    private String faDigits(String value) {
        if(value==null) return "";
        String digits="۰۱۲۳۴۵۶۷۸۹"; StringBuilder b=new StringBuilder();
        for(char c:value.toCharArray()) b.append(c>='0' && c<='9'?digits.charAt(c-'0'):c);
        return b.toString();
    }    private String faNumber(long n) {
        String v=String.format(Locale.US,"%,d",n).replace(',', '٬');
        String digits="۰۱۲۳۴۵۶۷۸۹"; StringBuilder b=new StringBuilder();
        for(char c:v.toCharArray()) b.append(c>='0' && c<='9'?digits.charAt(c-'0'):c);
        return b.toString();
    }    private String fundSummary() {
        long members=0, active=0, loans=0, open=0, principal=0;
        long deposits=0, withdrawals=0, received=0, paid=0, repayments=0;
        long otherIncome=0, otherExpense=0, feeIncome=0;
        long emergencyCount=0, emergencyPoints=0;
        try(Cursor c=db.getMembers("")) {
            while(c.moveToNext()) { members++; if(c.getInt(5)==1) active++; }
        }
        try(Cursor c=db.reportLoans(-1)) {
            while(c.moveToNext()) {
                loans++;
                long p=c.getLong(2);
                principal+=p;
                if("ACTIVE".equals(c.getString(5))) open++;
                // This is the scheduled/assessed fee, not necessarily cash already received.
                java.math.BigDecimal fee=java.math.BigDecimal.valueOf(p)
                    .multiply(java.math.BigDecimal.valueOf(c.getDouble(6)))
                    .divide(java.math.BigDecimal.valueOf(100),0,java.math.RoundingMode.HALF_UP);
                feeIncome+=fee.longValue();
            }
        }
        try(Cursor c=db.reportTransactions(-1)) {
            while(c.moveToNext()) {
                long value=c.getLong(4);
                boolean incoming="دریافت".equals(c.getString(2));
                String category=c.getString(3);
                if(incoming) received+=value; else paid+=value;
                if("سهم عضویت ماهانه".equals(category) && incoming) deposits+=value;
                if("عودت مانده سهام عضویت".equals(category) && !incoming) withdrawals+=value;
                if("پرداخت قسط تسهیلات".equals(category) && incoming) repayments+=value;
                if("سایر موارد".equals(category)) {
                    if(incoming) otherIncome+=value; else otherExpense+=value;
                }
            }
        }
        try(Cursor c=db.emergencyRecords()) {
            while(c.moveToNext()) { emergencyCount++; emergencyPoints+=c.getLong(1); }
        }
        long remaining=Math.max(0,principal-repayments);
        String t=" تومان", line="───────────────\n";
        StringBuilder out=new StringBuilder("صندوق مهر و همبستگی قشم\n═══════════════\n");
        out.append("موجودی صندوق: ").append(faNumber((received-paid-principal)/10)).append(t).append("\n")
           .append("سپرده خالص اعضا: ").append(faNumber((deposits-withdrawals)/10)).append(t).append("\n").append(line)
           .append("کل دریافت‌ها: ").append(faNumber(received/10)).append(t).append("\n")
           .append("کل پرداخت‌ها: ").append(faNumber(paid/10)).append(t).append("\n")
           .append("واریز سهم عضویت: ").append(faNumber(deposits/10)).append(t).append("\n")
           .append("عودت سپرده اعضا: ").append(faNumber(withdrawals/10)).append(t).append("\n\n")
           .append("تسهیلات اقساطی: ").append(faNumber(loans)).append(" مورد | اصل: ").append(faNumber(principal/10)).append(t).append("\n")
           .append("اقساط دریافت‌شده: ").append(faNumber(repayments/10)).append(t).append("\n")
           .append("مانده اصل تسهیلات (پس از کسر اقساط ثبت‌شده): ").append(faNumber(remaining/10)).append(t).append("\n")
           .append("تسهیلات اقساطی تسویه‌نشده بر اساس وضعیت ثبت‌شده: ").append(faNumber(open)).append(" مورد\n").append(line)
           .append("انتقال امتیاز اضطراری: ").append(faNumber(emergencyCount)).append(" مورد\n")
           .append("جمع امتیازهای منتقل‌شده: ").append(faNumber(emergencyPoints)).append(" امتیاز\n\n")
           .append("کارمزد محاسبه‌شده تسهیلات: ").append(faNumber(feeIncome/10)).append(t).append("\n")
           .append("سایر دریافت‌های ثبت‌شده: ").append(faNumber(otherIncome/10)).append(t).append("\n")
           .append("سایر پرداخت‌های ثبت‌شده: ").append(faNumber(otherExpense/10)).append(t).append("\n").append(line)
           .append("تعداد کل اعضا: ").append(faNumber(members)).append("\n")
           .append("اعضای کنونی: ").append(faNumber(active)).append("\n")
           .append("اعضای انصرافی: ").append(faNumber(members-active)).append("\n").append(line)
           .append("جمع تسهیلات اقساطی ثبت‌شده: ").append(faNumber(loans)).append(" مورد\n")
           .append("جمع انتقال‌های امتیاز اضطراری: ").append(faNumber(emergencyCount)).append(" مورد");
        return out.toString();
    }
    private void smsFundSummary() {
        String out=fundSummary();
        new AlertDialog.Builder(this).setTitle("پیش‌نمایش گزارش پیامکی").setMessage(out)
          .setNegativeButton("انصراف",null).setPositiveButton("ارسال پیامک",(d,w)->{
            android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_SENDTO,android.net.Uri.parse("smsto:"));
            i.putExtra("sms_body",out);
            try { startActivity(i); } catch(Exception e) { toast("برنامه پیامک پیدا نشد."); }
          }).show();
    }
    private void printSummary() {
        StringBuilder out=new StringBuilder(fundSummary()).append("\n\nجزئیات اعضا و تسهیلات\n");
        long total=0, active=0, deposits=0, loans=0, principal=0;
        try(Cursor c=db.getMembers("")) { while(c.moveToNext()) { total++; if(c.getInt(5)==1) active++; } }
        try(Cursor c=db.reportTransactions(-1)) {
            while(c.moveToNext()) if("سهم عضویت ماهانه".equals(c.getString(3))) deposits++;
        }
        try(Cursor c=db.reportLoans(-1)) {
            while(c.moveToNext()) { loans++; principal+=c.getLong(2); }
        }
        out.append("کل اعضای ثبت‌شده: ").append(total).append("\nاعضای فعال: ").append(active)
          .append("\nتعداد واریزهای سهم عضویت: ").append(deposits)
          .append("\nتعداد تسهیلات: ").append(loans).append("\nمجموع اصل تسهیلات: ").append(money(principal/10)).append(" تومان\n\nجزئیات اعضا:\n");
        try(Cursor members=db.getMembers("")) {
            while(members.moveToNext()) {
                long id=members.getLong(0); int count=0, lc=0; long sum=0;
                try(Cursor t=db.reportTransactions(id)) {
                    while(t.moveToNext()) if("سهم عضویت ماهانه".equals(t.getString(3))) {count++;sum+=t.getLong(4);}
                }
                out.append(members.getString(2)).append(" ").append(members.getString(3))
                   .append(" | ").append(members.getInt(5)==1?"فعال":"غیرفعال")
                   .append("\nتعداد واریز سهم: ").append(count).append(" | جمع: ").append(money(sum/10)).append(" تومان\n");
                try(Cursor l=db.reportLoans(id)) {
                    while(l.moveToNext()) {
                        lc++;
                        out.append("تسهیلات: ").append(money(l.getLong(2)/10)).append(" تومان | تاریخ: ")
                           .append(l.getString(4)).append(" | اقساط: ").append(l.getInt(3))
                           .append(" | کارمزد: ").append(l.getDouble(6)).append("% | وضعیت: ").append(l.getString(5)).append("\n");
                    }
                }
                out.append("تعداد تسهیلات عضو: ").append(lc).append("\n\n");
            }
        }
        android.print.PrintManager pm=(android.print.PrintManager)getSystemService(PRINT_SERVICE);
        android.webkit.WebView web=new android.webkit.WebView(this);
        web.setWebViewClient(new android.webkit.WebViewClient(){
            @Override public void onPageFinished(android.webkit.WebView view,String url) {
                pm.print("گزارش صندوق",view.createPrintDocumentAdapter("گزارش صندوق"),null);
            }
        });
        String html="<html dir='rtl'><meta charset='UTF-8'><body style='font-family:sans-serif;white-space:pre-wrap;line-height:1.8'>"
          +android.text.TextUtils.htmlEncode(out.toString())+"</body></html>";
        web.loadDataWithBaseURL(null,html,"text/html","UTF-8",null);
    }
    private void report(long id,boolean sms) {
        String from="", to="", category="";
        if(reportFrom!=null && reportFrom.isShown()) {
            from=reportFrom.getText().toString(); to=reportTo.getText().toString();
            if(!from.isEmpty() && !to.isEmpty() && from.compareTo(to)>0) { toast("بازه تاریخ معتبر نیست."); return; }
            if(reportCategory.getSelectedItemPosition()>0) category=reportCategory.getSelectedItem().toString();
        }
        StringBuilder out=new StringBuilder("گزارش صندوق مهر و همبستگی قشم\n");
        String phone="";
        if(id>=0) try(Cursor c=db.getMember(id)) {
            if(c.moveToFirst()) { out.append(c.getString(2)).append(" ").append(c.getString(3)).append("\n"); phone=c.getString(4); }
        }
        long received=0, paid=0;
        out.append("تسهیلات:\n");
        try(Cursor c=db.reportLoans(id)) {
            while(c.moveToNext()) out.append(c.getString(0)).append(" ").append(c.getString(1))
                .append(" | ").append(c.getString(4)).append(" | ").append(money(c.getLong(2)/10))
                .append(" تومان | اقساط ").append(c.getInt(3)).append(" | ").append(c.getString(5)).append("\n");
        }
        out.append("گردش تراکنش‌ها:\n");
        try(Cursor c=db.reportTransactions(id)) {
            while(c.moveToNext()) {
                String date=c.getString(5);
                if((!from.isEmpty() && date.compareTo(from)<0) || (!to.isEmpty() && date.compareTo(to)>0)
                    || (!category.isEmpty() && !category.equals(c.getString(3)))) continue;
                long value=c.getLong(4)/10;
                if("دریافت".equals(c.getString(2))) received+=value; else paid+=value;
                out.append(c.getString(0)).append(" ").append(c.getString(1)).append(" | ")
                  .append(c.getString(5)).append(" | ").append(c.getString(2)).append(" | ")
                  .append(c.getString(3)).append(" | ").append(money(value)).append(" تومان\n");
            }
        }
        out.append("جمع دریافت: ").append(money(received)).append(" تومان\nجمع پرداخت: ").append(money(paid)).append(" تومان");
        if(sms) {
            if(id>=0) {
                String name="";
                try(Cursor c=db.getMember(id)) { if(c.moveToFirst()) name=c.getString(2)+" "+c.getString(3); }
                long deposits=0, withdrawals=0, loanPayments=0, monthly=0;
                int depositCount=0;
                try(Cursor c=db.getContributionHistory(id)) {
                    if(c.moveToFirst()) monthly=c.getLong(1);
                }
                try(Cursor c=db.reportTransactions(id)) {
                    while(c.moveToNext()) {
                        String day=c.getString(5), kind=c.getString(2), cat=c.getString(3);
                        if((!from.isEmpty() && day.compareTo(from)<0) || (!to.isEmpty() && day.compareTo(to)>0)
                            || (!category.isEmpty() && !category.equals(cat))) continue;
                        long value=c.getLong(4)/10;
                        if("دریافت".equals(kind) && "سهم عضویت ماهانه".equals(cat)) { deposits+=value; depositCount++; }
                        if("پرداخت".equals(kind) && ("عودت مانده سهام عضویت".equals(cat) || "تسویه کامل حساب عضو".equals(cat))) withdrawals+=value;
                        if("دریافت".equals(kind) && "پرداخت قسط تسهیلات".equals(cat)) loanPayments+=value;
                    }
                }
                out=new StringBuilder(fundName()).append("\n\n").append(name)
                    .append("\nسهم ماهانه: ").append(money(monthly))
                    .append("\nواریز سهم: ").append(depositCount).append(" نوبت")
                    .append("\nموجودی اندوخته: ").append(money(deposits-withdrawals))
                    .append("\n\nتسهیلات:\n");
                long principal=0; int loanCount=0;
                try(Cursor c=db.reportLoans(id)) {
                    while(c.moveToNext()) {
                        if(!"ACTIVE".equals(c.getString(5))) continue;
                        principal+=c.getLong(2)/10; loanCount++;
                        out.append("فعال: ").append(money(c.getLong(2)/10)).append(" | ").append(c.getInt(3)).append(" قسط\n");
                    }
                }
                if(loanCount==0) out.append("تسهیلات فعال ندارد\n");
                out.append("پرداختی: ").append(money(loanPayments))
                   .append("\nمانده: ").append(money(Math.max(0,principal-loanPayments)));
            }
            if(phone==null || phone.trim().isEmpty()){toast("شماره موبایل ثبت نشده است.");return;}
            android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_SENDTO,
                android.net.Uri.fromParts("smsto",phone,null));
            i.putExtra("sms_body",out.toString());            try { startActivity(i); } catch(Exception e){toast("برنامه پیامک پیدا نشد.");}
        } else {
            final String reportText=out.toString();
            new AlertDialog.Builder(this).setTitle("گزارش").setMessage(reportText)
                .setPositiveButton("بستن",null).setNeutralButton("اشتراک‌گذاری",(d,w)->{
                    android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_SEND);
                    i.setType("text/plain"); i.putExtra(android.content.Intent.EXTRA_TEXT,reportText);                    startActivity(android.content.Intent.createChooser(i,"ارسال گزارش"));
                }).show();
        }    }
    private void showEmergency() {
        base("وام‌های اضطراری");
        body.addView(text("دفتر ثبت انتقال امتیاز صندوق به بانک؛ صرفاً جهت یادداشت و گزارش، بدون تغییر موجودی یا تسهیلات قرض‌الحسنه.",16,ink,false));
        body.addView(button("＋ ثبت انتقال امتیاز",this::addEmergency));
        body.addView(button("چاپ گزارش وام‌های اضطراری",()->printEmergency()));
        body.addView(text("سوابق انتقال امتیاز",19,navy,true));
        int count=0; long total=0;
        try(Cursor c=db.emergencyRecords()) {
            while(c.moveToNext()) {
                count++; total+=c.getLong(1);
                TextView t=text(c.getString(0)+"\nمبلغ وام اضطراری (تومان): "+faNumber(c.getLong(1))+
                    "\nتاریخ: "+c.getString(2)+"\nیادداشت: "+c.getString(3),16,ink,false);
                t.setBackground(panel(Color.WHITE,12));
                long id=c.getLong(4);
                String recipient=c.getString(0);
                LinearLayout row=new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
                TextView more=text("⋮",26,navy,true);
                more.setGravity(Gravity.CENTER);
                more.setContentDescription("گزینه‌های وام اضطراری");
                more.setBackgroundColor(Color.WHITE);
                row.addView(more,new LinearLayout.LayoutParams(dp(52),-1));
                more.setOnClickListener(v->showEmergencyRecordMenu(more,id,recipient));
                body.addView(row);
                documentButton("emergency",id);
            }
        }
        if(count==0) body.addView(text("هنوز انتقال امتیازی ثبت نشده است.",15,ink,false));
        body.addView(text("تعداد انتقال: "+faNumber(count)+" | جمع مبلغ (تومان): "+faNumber(total),17,navy,true));
    }
    private void showEmergencyRecordMenu(View anchor,long id,String recipient) {
        android.widget.PopupMenu menu=new android.widget.PopupMenu(this,anchor);
        menu.getMenu().add("ویرایش وام اضطراری");
        menu.getMenu().add("حذف وام اضطراری");
        menu.setOnMenuItemClickListener(item->{
            if(item.getTitle().toString().startsWith("ویرایش")) {
                editEmergency(id);
            } else {
                new AlertDialog.Builder(this).setTitle("حذف وام اضطراری")
                    .setMessage("سابقه وام اضطراری و پیوست آن برای همیشه حذف شود؟")
                    .setNegativeButton("انصراف",null)
                    .setPositiveButton("حذف",(d,w)->{
                        if(db.changeEmergency(id,"",0,"","",true,false,false,null,null)) {
                            toast("سابقه وام اضطراری حذف شد.");
                            if(loanListFilter==2 || loanListFilter==0) showLoans(); else showEmergency();
                        } else toast("حذف انجام نشد.");
                    }).show();
            }
            return true;
        });
        menu.show();
    }
    private void editEmergency(long id) {
        try(Cursor c=db.emergencyRecords()) {
            while(c.moveToNext()) if(c.getLong(4)==id) {
                emergencyForm(id,c.getString(0),c.getLong(1),c.getString(2),c.getString(3)); return;
            }
        }
        toast("رکورد پیدا نشد.");
    }
    private void addEmergency() { emergencyForm(-1,"",0,"",""); }
    private void emergencyForm(long editId,String oldName,long oldPoints,String oldDate,String oldNote) {
        base(editId>=0?"ویرایش انتقال امتیاز":"ثبت وام اضطراری / انتقال امتیاز");
        final boolean[] removeDoc={false};
        pendingDocument=null; pendingDocumentName=null;
        body.addView(text("عضو دریافت‌کننده را از فهرست اعضای ثبت‌شده جستجو و انتخاب کنید. این بخش انتقال امتیاز را ثبت می‌کند و به‌تنهایی تراکنش نقدی یا وام اقساطی ایجاد نمی‌کند.",15,ink,false));
        MemberSelection recipient=memberPicker();
        EditText points=field("مبلغ وام اضطراری (تومان)",InputType.TYPE_CLASS_NUMBER);
        EditText date=field("تاریخ انتقال",InputType.TYPE_CLASS_TEXT);
        EditText note=field("یادداشت و توضیحات (اختیاری)",InputType.TYPE_CLASS_TEXT);
        documentLabel=text("درخواست وام اضطراری: پیوستی انتخاب نشده",14,ink,false); body.addView(documentLabel);
        if(editId>=0) {
            boolean found=false;
            for(java.util.Map.Entry<String,Long> entry:recipient.ids.entrySet()) {
                if(entry.getKey().equals(oldName)) { recipient.input.setText(entry.getKey(),false); found=true; break; }
            }
            if(!found) recipient.input.setText(oldName,false);
            points.setText(String.valueOf(oldPoints)); date.setText(oldDate); note.setText(oldNote);
            try(Cursor c=db.document("emergency",editId)) { if(c.moveToFirst()) documentLabel.setText("پیوست فعلی: "+c.getString(0)); }
            body.addView(button("حذف پیوست فعلی",()->{pendingDocument=null;pendingDocumentName=null;removeDoc[0]=true;documentLabel.setText("پیوست در زمان ذخیره حذف می‌شود.");}));
        }
        body.addView(button("انتخاب یا جایگزینی پیوست",()->{removeDoc[0]=false;chooseDocument();}));
        body.addView(button("ذخیره انتقال امتیاز",()->{
            long memberId=recipient.selectedId();
            String name=recipient.input.getText().toString().trim();
            String day=toEnglishDigits(date.getText().toString().trim());
            long n=amount(points);
            if(memberId<0) { toast("عضو را از فهرست پیشنهادها انتخاب کنید؛ تایپ نام به‌تنهایی کافی نیست."); return; }
            if(n<=0 || !validDate(day)) { toast("تعداد امتیاز و تاریخ را صحیح وارد کنید."); return; }
            if(editId>=0) {
                if(db.changeEmergency(editId,name,n,day,note.getText().toString().trim(),false,pendingDocument!=null,removeDoc[0],pendingDocumentName,pendingDocument)) {
                    pendingDocument=null; pendingDocumentName=null; toast("انتقال و پیوست ویرایش شد."); showEmergency();
                } else toast("ویرایش انجام نشد.");
                return;
            }
            long id=db.addEmergency(name,n,day,note.getText().toString().trim());
            if(pendingDocument!=null) try { db.saveDocument("emergency",id,pendingDocumentName,pendingDocument); } catch(Exception e) { toast("انتقال ثبت شد ولی ذخیره پیوست ناموفق بود."); }
            toast("انتقال امتیاز ثبت شد."); showEmergency();
        }));
        body.addView(button("بازگشت به سوابق",this::showEmergency));
    }
    private void printEmergency() {
        StringBuilder out=new StringBuilder("صندوق مهر و همبستگی قشم\nگزارش وام‌های اضطراری ـ انتقال امتیاز\n\n");
        long count=0,total=0;
        try(Cursor c=db.emergencyRecords()) {
            while(c.moveToNext()) {
                count++; total+=c.getLong(1);
                out.append(c.getString(0)).append(" | ").append(c.getString(2))
                  .append(" | مبلغ (تومان): ").append(faNumber(c.getLong(1))).append(" | ")
                  .append(c.getString(3)).append("\n");
            }
        }
        out.append("\nتعداد انتقال: ").append(faNumber(count)).append(" | جمع مبلغ (تومان): ").append(faNumber(total));
        android.print.PrintManager pm=(android.print.PrintManager)getSystemService(PRINT_SERVICE);
        android.webkit.WebView web=new android.webkit.WebView(this);
        web.setWebViewClient(new android.webkit.WebViewClient(){
            @Override public void onPageFinished(android.webkit.WebView view,String url) {
                pm.print("گزارش وام اضطراری",view.createPrintDocumentAdapter("گزارش وام اضطراری"),null);
            }
        });
        String html="<html dir='rtl'><meta charset='UTF-8'><body style='font-family:sans-serif;white-space:pre-wrap;line-height:1.8'>"
            +android.text.TextUtils.htmlEncode(out.toString())+"</body></html>";
        web.loadDataWithBaseURL(null,html,"text/html","UTF-8",null);
    }
    private int transactionFilter=0;
    private void showTransactions() {
        base("گردش تراکنش‌ها");
        String[] filters={"همه تراکنش‌ها","سهم عضویت ماهانه","پرداخت قسط تسهیلات",
            "پرداخت تسهیلات","تسویه کامل حساب عضو","عودت مانده سهام عضویت","سایر موارد"};
        body.setPadding(dp(14),dp(14),dp(14),dp(100));
        body.addView(text("دسته‌بندی تراکنش‌ها",16,ink,true));
        Spinner filter=new Spinner(this); setOptions(filter,filters); filter.setSelection(transactionFilter); body.addView(filter);
        filter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id) {
                if(pos!=transactionFilter){transactionFilter=pos;showTransactions();}
            }
            public void onNothingSelected(android.widget.AdapterView<?> p){}
        });
        if(transactionFilter==3) {
            try(Cursor c=db.getLoans()) {
                while(c.moveToNext()) {
                    long id=c.getLong(0); String name=c.getString(1)+" "+c.getString(2);
                    long principal=c.getLong(3); int count=c.getInt(4); String date=c.getString(5);
                    body.addView(text(name+"\nپرداخت تسهیلات: "+money(principal/10)+" تومان\nتاریخ: "+date,15,ink,true));
                    body.addView(button("ویرایش تسهیلات",()->editLoanRecord(id,name,principal,count,date)));
                    body.addView(button("حذف تسهیلات",()->confirmDeleteLoan(id,name)));
                }
            }
        }
        try (Cursor c = db.getTransactions()) {
            int shown=0;
            while (c.moveToNext()) {
                String category=c.getString(4);
                if(transactionFilter==3) continue;
                if(transactionFilter>0 && !(filters[transactionFilter].equals(category)
                    || (transactionFilter==4 && "تسویه کامل حساب عضو".equals(category))
                    || (transactionFilter==5 && "عودت مانده اندوخته عضو".equals(category))
                    || (transactionFilter==6 && !java.util.Arrays.asList(filters).contains(category)
                        && !"تسویه کامل حساب عضو".equals(category) && !"عودت مانده اندوخته عضو".equals(category)))) continue;
                shown++;
                String item = c.getString(1) + " " + c.getString(2)
                        + "\nنوع: " + c.getString(3) + " | " + c.getString(4)
                        + "\nمبلغ: " + money(c.getLong(5) / 10) + " تومان"
                        + "\nتاریخ: " + c.getString(6)
                        + (c.getString(7)==null || c.getString(7).trim().isEmpty() ? "" : "\nکد / شماره پیگیری: "+c.getString(7));
                TextView view = text(item, 15, ink, true);
                view.setPadding(dp(14),dp(12),dp(14),dp(12));
                view.setBackgroundColor(Color.WHITE);
                LinearLayout row=new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundColor(Color.WHITE);
                row.addView(view,new LinearLayout.LayoutParams(0,-2,1));
                long tid=c.getLong(0);
                TextView more=text("⋮",26,navy,true);
                more.setGravity(Gravity.CENTER);
                more.setContentDescription("گزینه‌های تراکنش");
                more.setBackgroundColor(Color.WHITE);
                row.addView(more,new LinearLayout.LayoutParams(dp(52),-1));
                more.setOnClickListener(v->{
                    android.widget.PopupMenu menu=new android.widget.PopupMenu(this,more);
                    menu.getMenu().add("ویرایش تراکنش");
                    menu.getMenu().add("حذف تراکنش");
                    menu.setOnMenuItemClickListener(mi->{
                        if(mi.getTitle().toString().equals("ویرایش تراکنش")) {
                            transactionForm(-1,false,tid);
                        } else {
                            new AlertDialog.Builder(this).setTitle("حذف تراکنش")
                                .setMessage("تراکنش و رسید آن برای همیشه حذف شود؟")
                                .setNegativeButton("انصراف",null)
                                .setPositiveButton("حذف",(d,w)->{
                                    if(db.editTransaction(tid,0,"","",0,"","",true,false,false,null,null)){
                                        toast("تراکنش حذف شد.");showTransactions();
                                    } else toast("حذف انجام نشد.");
                                }).show();
                        }
                        return true;
                    });
                    menu.show();
                });
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
                lp.setMargins(0,dp(8),0,dp(8)); body.addView(row,lp);
                try(Cursor receipt=db.receipt(tid)) {
                    if(receipt.moveToFirst()) {
                        String filename=receipt.getString(0);
                        body.addView(button("دریافت رسید: "+filename,()->exportReceipt(tid,filename)));
                    }
                }
            }
            if(shown==0 && transactionFilter!=3) body.addView(text("تراکنشی در این دسته وجود ندارد.",15,ink,false));
        }
        android.view.View scroll=root.getChildAt(1);
        root.removeView(scroll);
        android.widget.FrameLayout page=new android.widget.FrameLayout(this);
        root.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        page.addView(scroll,new android.widget.FrameLayout.LayoutParams(-1,-1));
        TextView fab=text("＋",30,Color.WHITE,true);
        fab.setGravity(Gravity.CENTER);
        fab.setContentDescription("ثبت تراکنش جدید");
        fab.setBackground(gradient(0xff08a9b8,0xff075f8c,40));
        fab.setElevation(dp(9));
        fab.setOnClickListener(v->showTransaction());
        android.widget.FrameLayout.LayoutParams fabParams=new android.widget.FrameLayout.LayoutParams(
            dp(58),dp(58),Gravity.BOTTOM|Gravity.RIGHT);
        fabParams.setMargins(0,0,dp(20),dp(20));
        page.addView(fab,fabParams);
    }
}
