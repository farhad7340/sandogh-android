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
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

public class MainActivity extends Activity {
    private final int navy = Color.rgb(16, 29, 53);
    private final int teal = Color.rgb(22, 184, 176);
    private final int pale = Color.rgb(241, 246, 249);
    private final int ink = Color.rgb(31, 45, 61);

    private DatabaseHelper db;
    private LinearLayout root, body;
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
        getWindow().setStatusBarColor(navy);
        getWindow().setNavigationBarColor(navy);
        db = new DatabaseHelper(this);
        prefs = getSharedPreferences("sandogh_settings", MODE_PRIVATE);
        showDashboard();
    }

    private int getFee() { return prefs.getInt("loan_fee", 3); }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.RIGHT); t.setTextDirection(View.TEXT_DIRECTION_RTL);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(8, 8, 8, 8);
        return t;
    }

    private Button button(String s, Runnable action) {
        Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(teal));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private android.graphics.drawable.GradientDrawable panel(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private void base(String title) {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(Color.rgb(244,247,251));
        TextView header = text(title, 23, Color.WHITE, true);
        header.setBackgroundColor(navy); header.setPadding(dp(20),dp(20),dp(20),dp(20));
        root.addView(header);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        body = new LinearLayout(this); body.setPadding(dp(16),dp(16),dp(16),dp(24));
        body.setOrientation(LinearLayout.VERTICAL); scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav = new LinearLayout(this); nav.setBackgroundColor(navy);
        nav.setGravity(Gravity.CENTER); nav.setPadding(dp(4),dp(6),dp(4),dp(6));
        String[] labels={"خانه","اعضا","تسهیلات","تراکنش"};
        Runnable[] actions={this::showDashboard,this::showMembers,this::showLoans,this::showTransactions};
        for(int i=0;i<labels.length;i++){
            TextView t=text(labels[i],14,Color.WHITE,true); t.setGravity(Gravity.CENTER);
            t.setPadding(0,dp(12),0,dp(12)); final Runnable action=actions[i];
            t.setOnClickListener(v->action.run()); nav.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        }
        root.addView(nav); setContentView(root);
    }
    private void card(String title, String value) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18),dp(12),dp(18),dp(12)); c.setBackground(panel(Color.WHITE,18));
        c.setElevation(dp(2));
        c.addView(text(title,15,ink,false)); c.addView(text(value,26,Color.rgb(0,126,133),true));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,0,0,dp(12)); body.addView(c,lp);
    }
    private void actionTile(String label, Runnable action) {
        TextView t=text(label,17,navy,true); t.setBackground(panel(Color.WHITE,14));
        t.setPadding(dp(18),dp(17),dp(18),dp(17)); t.setElevation(dp(1));
        t.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,0,0,dp(10)); body.addView(t,lp);
    }
    private void showDashboard() {
        base("صندوق مهر و همبستگی قشم");
        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER);
        hero.setBackground(panel(navy,24));
        hero.setPadding(dp(18),dp(20),dp(18),dp(20));
        int logoId=getResources().getIdentifier("fund_logo","drawable",getPackageName());
        if(logoId!=0){
            android.widget.ImageView logo=new android.widget.ImageView(this);
            logo.setImageResource(logoId);
            logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            logo.setContentDescription("نشان صندوق");
            hero.addView(logo,new LinearLayout.LayoutParams(dp(120),dp(120)));
        }
        TextView heading=text("سامانه مدیریت صندوق",22,Color.WHITE,true);
        heading.setGravity(Gravity.CENTER); hero.addView(heading);
        TextView sub=text("اعضا، تسهیلات و گردش مالی",14,Color.rgb(195,218,230),false);
        sub.setGravity(Gravity.CENTER); hero.addView(sub);
        body.addView(hero);
        body.addView(text("نمای کلی",19,navy,true));
        LinearLayout stats=new LinearLayout(this);
        stats.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        body.addView(stats);
        dashboardStat(stats,"اعضای فعال",String.valueOf(db.getMemberCount()),this::showMembers);
        dashboardStat(stats,"تسهیلات فعال",String.valueOf(db.getActiveLoanCount()),this::showLoans);
        body.addView(text("عملیات صندوق",19,navy,true));
        actionTile("＋  ثبت عضو جدید",this::showAddMember);
        actionTile("＋  ثبت تسهیلات",this::showLoan);
        actionTile("＋  ثبت تراکنش",this::showTransaction);
        body.addView(text("مدیریت و گزارش",19,navy,true));
        actionTile("اعضا و سهم ماهانه",this::showMembers);
        actionTile("فهرست تسهیلات",this::showLoans);
        actionTile("گردش تراکنش‌ها",this::showTransactions);
        actionTile("تنظیمات کارمزد",this::showSettings);
    }

    private void dashboardStat(LinearLayout parent,String label,String value,Runnable action) {
        LinearLayout tile=new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(panel(Color.WHITE,18));
        tile.setPadding(dp(12),dp(12),dp(12),dp(12));
        tile.setElevation(dp(2));
        tile.addView(text(label,14,ink,false));
        tile.addView(text(value,26,Color.rgb(0,126,133),true));
        tile.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMargins(dp(4),dp(4),dp(4),dp(8)); parent.addView(tile,lp);
    }

    private void showSettings() {
        base("تنظیمات صندوق");
        body.addView(text("تنظیم کارمزد تسهیلات", 19, navy, true));
        body.addView(text("این تغییر فقط روی تسهیلاتی اثر می‌گذارد که از این پس ثبت می‌شوند.", 14, ink, false));
        Spinner sp = new Spinner(this);
        String[] fees = {"۰ درصد", "۱ درصد", "۲ درصد", "۳ درصد", "۴ درصد"};
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, fees);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(a); sp.setSelection(getFee()); body.addView(sp);
        body.addView(button("ذخیره تنظیمات", () -> {
            prefs.edit().putInt("loan_fee", sp.getSelectedItemPosition()).apply();
            toast("تنظیم کارمزد ذخیره شد."); showDashboard();
        }));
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
                    String masked = nid != null && nid.length() == 10
                            ? nid.substring(0, 3) + "****" + nid.substring(7) : nid;
                    long monthly = db.getCurrentContribution(id);
                    TextView item = text(c.getString(2) + " " + c.getString(3)
                            + "\nکد ملی: " + masked
                            + "\nموبایل: " + (c.getString(4) == null ? "" : c.getString(4))
                            + "\nسهم ماهانه فعلی: " + money(monthly) + " تومان"
                            + "\nبرای مشاهده پرونده و تغییر سهم لمس کنید",
                            15, ink, true);
                    item.setBackgroundColor(Color.WHITE); item.setPadding(16, 18, 16, 18);
                    item.setOnClickListener(v -> showMemberDetails(id));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    lp.setMargins(0, 8, 0, 8); results.addView(item, lp);
                }
                if (!found) results.addView(text("عضوی پیدا نشد.", 15, ink, false));
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int count, int after) {}
            public void onTextChanged(CharSequence s, int st, int before, int count) { refresh.run(); }
            public void afterTextChanged(Editable e) {}
        });
        body.addView(button("＋ افزودن عضو", this::showAddMember));
        refresh.run();
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(this); e.setHint(hint); e.setInputType(type);
        e.setSingleLine(true); e.setTextDirection(View.TEXT_DIRECTION_RTL);
        body.addView(e); return e;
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
            if (db.addMember(n, f, l, m, j, share)) {
                new AlertDialog.Builder(this).setTitle("ثبت موفق")
                        .setMessage("عضو با موفقیت ثبت شد.")
                        .setPositiveButton("باشه", (d, w) -> showMembers()).show();
            } else toast("ثبت عضو انجام نشد؛ ممکن است کد ملی تکراری باشد.");
        }));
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
        long current = db.getCurrentContribution(memberId);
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
        body.addView(button("بازگشت به اعضا", this::showMembers));
    }

    private void showChangeContribution(long memberId, long current) {
        base("تغییر سهم ماهانه");
        body.addView(text("مبلغ فعلی: " + money(current) + " تومان", 16, navy, true));
        EditText newAmount = field("مبلغ جدید سهم ماهانه به تومان", InputType.TYPE_CLASS_NUMBER);
        EditText effective = field("تاریخ اجرای مبلغ جدید (مثلاً ۱۴۰۵/۱۰/۰۱)", InputType.TYPE_CLASS_TEXT);
        body.addView(text("مبلغ جدید از تاریخ تعیین‌شده معتبر است. سوابق قبلی حذف یا بازنویسی نمی‌شوند.", 14, ink, false));
        body.addView(button("ثبت تغییر مبلغ", () -> {
            long value = amount(newAmount);
            String date = toEnglishDigits(effective.getText().toString().trim());
            if (value <= 0) { toast("مبلغ جدید باید بیشتر از صفر باشد."); return; }
            if (!validDate(date)) { toast("تاریخ را به شکل سال/ماه/روز وارد کنید."); return; }
            if (db.addContributionRate(memberId, value, date)) {
                toast("مبلغ سهم ماهانه تغییر کرد."); showMemberDetails(memberId);
            } else toast("تغییر ثبت نشد. تاریخ نباید از آخرین تغییر قدیمی‌تر باشد.");
        }));
    }

    private String toEnglishDigits(String s) {
        return s.replace('۰','0').replace('۱','1').replace('۲','2').replace('۳','3')
                .replace('۴','4').replace('۵','5').replace('۶','6').replace('۷','7')
                .replace('۸','8').replace('۹','9').replace('٠','0').replace('١','1')
                .replace('٢','2').replace('٣','3').replace('٤','4').replace('٥','5')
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
        return date.matches("[0-9]{4}/(0[1-9]|1[0-2])/(0[1-9]|[12][0-9]|3[01])");
    }

    private String money(long value) { return String.format(Locale.US, "%,d", value); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private MemberSelection memberPicker() {
        MemberSelection selection = new MemberSelection();
        selection.input = new AutoCompleteTextView(this);
        selection.input.setHint("نام یا کد ملی عضو را جستجو و انتخاب کنید");
        selection.input.setThreshold(1);
        selection.input.setTextDirection(View.TEXT_DIRECTION_RTL);
        ArrayList<String> names = new ArrayList<>();
        try (Cursor c = db.getMembers("")) {
            while (c.moveToNext()) {
                if (c.getInt(5) != 1) continue;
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
            long n = Long.parseLong(toEnglishDigits(e.getText().toString().trim()));
            return n > 0 ? n : 0;
        } catch (Exception ex) { return 0; }
    }

    private long tomanToRial(long toman) {
        if (toman <= 0 || toman > Long.MAX_VALUE / 10) return 0;
        return toman * 10;
    }

    private void showLoan() {
        base("ثبت تسهیلات");
        body.addView(text("مشخصات تسهیلات", 19, navy, true));
        body.addView(text("انتخاب عضو", 14, ink, true));
        MemberSelection member = memberPicker();
        EditText principal = field("مبلغ تسهیلات به تومان", InputType.TYPE_CLASS_NUMBER);
        EditText count = field("تعداد اقساط", InputType.TYPE_CLASS_NUMBER);
        EditText interval = field("فاصله اقساط به ماه", InputType.TYPE_CLASS_NUMBER);
        EditText date = field("تاریخ پرداخت تسهیلات (سال/ماه/روز)", InputType.TYPE_CLASS_TEXT);
        body.addView(text("کارمزد این تسهیلات: " + getFee() + " درصد", 16, teal, true));
        body.addView(button("ثبت تسهیلات", () -> {
            long memberId = member.selectedId();
            long principalToman = amount(principal);
            long principalRial = tomanToRial(principalToman);
            int installments, months;
            try {
                installments = Integer.parseInt(toEnglishDigits(count.getText().toString().trim()));
                months = Integer.parseInt(toEnglishDigits(interval.getText().toString().trim()));
            } catch (Exception ex) { toast("تعداد اقساط و فاصله آن را درست وارد کنید."); return; }
            String paidAt = toEnglishDigits(date.getText().toString().trim());
            if (memberId < 0) { toast("ابتدا یک عضو را جستجو و انتخاب کنید."); return; }
            if (principalRial <= 0) { toast("مبلغ تسهیلات معتبر نیست."); return; }
            if (installments < 1 || installments > 1200 || months < 1 || months > 120) {
                toast("تعداد و فاصله اقساط معتبر نیست."); return;
            }
            if (!validDate(paidAt)) { toast("تاریخ پرداخت را صحیح وارد کنید."); return; }
            long result = db.addLoan(memberId, principalRial, installments, months, paidAt, getFee());
            if (result != -1) { toast("تسهیلات با موفقیت ثبت شد."); showLoans(); }
            else toast("ثبت تسهیلات انجام نشد.");
        }));
    }

    private void showTransaction() {
        base("ثبت تراکنش");
        body.addView(text("ثبت دریافت یا پرداخت", 19, navy, true));
        body.addView(text("انتخاب عضو", 14, ink, true));
        MemberSelection member = memberPicker();
        Spinner kind = new Spinner(this);
        String[] kinds = {"دریافت", "پرداخت"};
        ArrayAdapter<String> ka = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, kinds);
        ka.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        kind.setAdapter(ka); body.addView(kind);
        Spinner category = new Spinner(this);
        String[] categories = {"سهم عضویت ماهانه", "پرداخت قسط تسهیلات",
                "تسویه کامل حساب عضو", "عودت مانده سهام عضویت", "سایر موارد"};
        ArrayAdapter<String> ca = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, categories);
        ca.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        category.setAdapter(ca); body.addView(category);
        EditText value = field("مبلغ به تومان", InputType.TYPE_CLASS_NUMBER);
        EditText date = field("تاریخ تراکنش (سال/ماه/روز)", InputType.TYPE_CLASS_TEXT);
        EditText note = field("توضیحات (اختیاری)", InputType.TYPE_CLASS_TEXT);
        body.addView(button("ذخیره تراکنش", () -> {
            long memberId = member.selectedId();
            long rial = tomanToRial(amount(value));
            String happenedAt = toEnglishDigits(date.getText().toString().trim());
            String description = note.getText().toString().trim();
            if (memberId < 0) { toast("ابتدا عضو را انتخاب کنید."); return; }
            if (rial <= 0) { toast("مبلغ تراکنش معتبر نیست."); return; }
            if (!validDate(happenedAt)) { toast("تاریخ تراکنش را صحیح وارد کنید."); return; }
            long result = db.addTransaction(memberId, kind.getSelectedItem().toString(),
                    category.getSelectedItem().toString(), rial, happenedAt, description);
            if (result != -1) { toast("تراکنش با موفقیت ثبت شد."); showTransactions(); }
            else toast("ثبت تراکنش انجام نشد.");
        }));
    }

    private void showLoans() {
        base("فهرست تسهیلات");
        try (Cursor c = db.getLoans()) {
            if (c.getCount() == 0) body.addView(text("هنوز تسهیلاتی ثبت نشده است.", 15, ink, false));
            while (c.moveToNext()) {
                String item = c.getString(1) + " " + c.getString(2)
                        + "\nمبلغ: " + money(c.getLong(3) / 10) + " تومان"
                        + "\nتعداد اقساط: " + c.getInt(4)
                        + "\nکارمزد ثبت‌شده: " + c.getDouble(7) + "٪"
                        + "\nتاریخ پرداخت: " + c.getString(5)
                        + "\nوضعیت: " + c.getString(6);
                TextView view = text(item, 15, ink, true); view.setBackgroundColor(Color.WHITE);
                view.setPadding(16, 18, 16, 18);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.setMargins(0, 8, 0, 8); body.addView(view, lp);
            }
        }
        body.addView(button("＋ ثبت تسهیلات جدید", this::showLoan));
    }

    private void showTransactions() {
        base("فهرست تراکنش‌ها");
        try (Cursor c = db.getTransactions()) {
            if (c.getCount() == 0) body.addView(text("هنوز تراکنشی ثبت نشده است.", 15, ink, false));
            while (c.moveToNext()) {
                String item = c.getString(1) + " " + c.getString(2)
                        + "\nنوع: " + c.getString(3) + " | " + c.getString(4)
                        + "\nمبلغ: " + money(c.getLong(5) / 10) + " تومان"
                        + "\nتاریخ: " + c.getString(6);
                TextView view = text(item, 15, ink, true); view.setBackgroundColor(Color.WHITE);
                view.setPadding(16, 18, 16, 18);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.setMargins(0, 8, 0, 8); body.addView(view, lp);
            }
        }
        body.addView(button("＋ ثبت تراکنش جدید", this::showTransaction));
        body.addView(button("بازگشت به داشبورد", this::showDashboard));
    }
}
