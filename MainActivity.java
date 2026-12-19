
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
            String name = input.getText().toString().trim();
            Long id = ids.get(name);
            return id == null ? -1 : id;
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(navy);
        getWindow().setNavigationBarColor(navy);
        db = new DatabaseHelper(this);
        prefs = getSharedPreferences("sandogh_settings", MODE_PRIVATE);
        showDashboard();
    }

    private int getFee() {
        return prefs.getInt("loan_fee", 3);
    }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.RIGHT);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(8, 8, 8, 8);
        return t;
    }

    private Button button(String s, Runnable action) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(teal));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void base(String title) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(pale);

        TextView header = text(
                "صندوق مهر و همبستگی قشم | " + title,
                19, Color.WHITE, true);
        header.setBackgroundColor(navy);
        header.setPadding(16, 20, 16, 20);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setPadding(16, 16, 16, 24);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);

        root.addView(scroll,
                new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(navy);
        nav.setGravity(Gravity.CENTER);

        nav.addView(button("داشبورد", this::showDashboard));
        nav.addView(button("اعضا", this::showMembers));
        nav.addView(button("عضو جدید", this::showAddMember));

        root.addView(nav);
        setContentView(root);
    }

    private void card(String title, String value) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(16, 14, 16, 14);
        c.setBackgroundColor(Color.WHITE);

        c.addView(text(title, 14, ink, false));
        c.addView(text(value, 24, teal, true));

        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, 12);
        body.addView(c, lp);
    }

    private void showDashboard() {
        base("داشبورد");

        body.addView(text("خوش آمدید 👋", 22, navy, true));
        body.addView(text("نمای کلی صندوق", 15, ink, false));

        card("اعضای فعال",
                String.valueOf(db.getMemberCount()));

        card("تسهیلات فعال",
                String.valueOf(db.getActiveLoanCount()));

        card("کارمزد تسهیلات جدید",
                getFee() + " درصد");

        body.addView(button("⚙ تنظیم کارمزد تسهیلات",
                this::showSettings));

        body.addView(button("＋ ثبت عضو جدید",
                this::showAddMember));

        body.addView(button("مدیریت اعضا",
                this::showMembers));

        body.addView(button("ثبت تسهیلات جدید",
                this::showLoan));

        body.addView(button("ثبت تراکنش",
                this::showTransaction));

        body.addView(button("فهرست تسهیلات",
                this::showLoans));

        body.addView(button("فهرست تراکنش‌ها",
                this::showTransactions));

        body.addView(text(
                "اطلاعات صندوق روی همین گوشی ذخیره می‌شود.",
                13, ink, false));
    }

    private void showSettings() {
        base("تنظیمات صندوق");

        body.addView(text("تنظیم کارمزد تسهیلات", 19, navy, true));
        body.addView(text(
                "کارمزد فقط برای تسهیلاتی که از این به بعد ثبت می‌شوند تغییر می‌کند.",
                14, ink, false));

        Spinner feeSpinner = new Spinner(this);
        String[] fees = {"۰ درصد", "۱ درصد", "۲ درصد", "۳ درصد", "۴ درصد"};

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, fees);
        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);
        feeSpinner.setAdapter(adapter);
        feeSpinner.setSelection(getFee());

        body.addView(feeSpinner);

        body.addView(button("ذخیره تنظیمات", () -> {
            int fee = feeSpinner.getSelectedItemPosition();
            prefs.edit().putInt("loan_fee", fee).apply();
            toast("تنظیم کارمزد ذخیره شد.");
            showDashboard();
        }));
    }

    private void showMembers() {
        base("مدیریت اعضا");

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("جستجو با نام، کد ملی یا موبایل");
        search.setTextDirection(View.TEXT_DIRECTION_RTL);
        body.addView(search);

        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        body.addView(results);

        Runnable refresh = () -> {
            results.removeAllViews();

            try (Cursor c = db.getMembers(
                    search.getText().toString())) {

                while (c.moveToNext()) {
                    String nid = c.getString(1);
                    String masked = nid.length() == 10
                            ? nid.substring(0, 3) + "****" + nid.substring(7)
                            : nid;

                    TextView item = text(
                            c.getString(2) + " " + c.getString(3)
                                    + "\nکد ملی: " + masked
                                    + "\nموبایل: "
                                    + (c.getString(4) == null
                                    ? "" : c.getString(4)),
                            15, ink, true);

                    item.setBackgroundColor(Color.WHITE);
                    item.setPadding(16, 18, 16, 18);

                    LinearLayout.LayoutParams lp =
                            new LinearLayout.LayoutParams(-1, -2);
                    lp.setMargins(0, 8, 0, 8);
                    results.addView(item, lp);
                }

                if (c.getCount() == 0) {
                    results.addView(text(
                            "عضوی پیدا نشد.",
                            15, ink, false));
                }
            }
        };

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(
                    CharSequence s, int st, int count, int after) {}

            public void onTextChanged(
                    CharSequence s, int st, int before, int count) {
                refresh.run();
            }

            public void afterTextChanged(Editable e) {}
        });

        body.addView(button("＋ افزودن عضو",
                this::showAddMember));

        refresh.run();
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setTextDirection(View.TEXT_DIRECTION_RTL);
        body.addView(e);
        return e;
    }

    private void showAddMember() {
        base("ثبت عضو جدید");

        body.addView(text("پرونده عضو", 19, navy, true));

        EditText first = field("نام",
                InputType.TYPE_CLASS_TEXT);

        EditText last = field("نام خانوادگی",
                InputType.TYPE_CLASS_TEXT);

        EditText nid = field("کد ملی ۱۰ رقمی",
                InputType.TYPE_CLASS_NUMBER);

        EditText mobile = field("شماره موبایل",
                InputType.TYPE_CLASS_PHONE);

        EditText joined = field(
                "تاریخ عضویت (مثلاً ۱۴۰۵/۰۹/۲۷)",
                InputType.TYPE_CLASS_TEXT);

        body.addView(button("ذخیره عضو", () -> {
            String f = first.getText().toString().trim();
            String l = last.getText().toString().trim();
            String n = toEnglishDigits(
                    nid.getText().toString().trim());
            String m = mobile.getText().toString().trim();
            String j = joined.getText().toString().trim();

            if (f.isEmpty() || l.isEmpty()) {
                toast("نام و نام خانوادگی را وارد کنید.");
                return;
            }

            if (!n.matches("[0-9]{10}")) {
                toast("کد ملی باید دقیقاً ۱۰ رقم باشد.");
                return;
            }

            if (!validNationalId(n)) {
                toast("کد ملی واردشده معتبر نیست.");
                return;
            }

            if (j.isEmpty()) j = "ثبت نشده";

            if (db.addMember(n, f, l, m, j)) {
                new AlertDialog.Builder(this)
                        .setTitle("ثبت موفق")
                        .setMessage("عضو با موفقیت ثبت شد.")
                        .setPositiveButton("باشه",
                                (d, w) -> showMembers())
                        .show();
            } else {
                toast("این کد ملی قبلاً ثبت شده است.");
            }
        }));
    }

    private String toEnglishDigits(String s) {
        return s.replace('۰', '0').replace('۱', '1')
                .replace('۲', '2').replace('۳', '3')
                .replace('۴', '4').replace('۵', '5')
                .replace('۶', '6').replace('۷', '7')
                .replace('۸', '8').replace('۹', '9')
                .replace('٠', '0').replace('١', '1')
                .replace('٢', '2').replace('٣', '3')
                .replace('٤', '4').replace('٥', '5')
                .replace('٦', '6').replace('٧', '7')
                .replace('٨', '8').replace('٩', '9');
    }

    private boolean validNationalId(String code) {
        if (code.length() != 10 ||
                code.matches("(\\d)\\1{9}")) return false;

        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += (code.charAt(i) - '0') * (10 - i);
        }

        int r = sum % 11;
        int c = code.charAt(9) - '0';

        return (r < 2 && c == r) ||
                (r >= 2 && c == 11 - r);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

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

                long id = c.getLong(0);
                String name = c.getString(2) + " "
                        + c.getString(3) + " - "
                        + c.getString(1);

                names.add(name);
                selection.ids.put(name, id);
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                names);

        selection.input.setAdapter(adapter);
        body.addView(selection.input);

        return selection;
    }

    private long amount(EditText e) {
        try {
            long n = Long.parseLong(toEnglishDigits(
                    e.getText().toString().trim()));
            return n > 0 ? n : 0;
        } catch (Exception ex) {
            return 0;
        }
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

        EditText principal = field(
                "مبلغ تسهیلات به تومان",
                InputType.TYPE_CLASS_NUMBER);

        EditText count = field(
                "تعداد اقساط",
                InputType.TYPE_CLASS_NUMBER);

        EditText interval = field(
                "فاصله اقساط به ماه (مثلاً ۱)",
                InputType.TYPE_CLASS_NUMBER);

        EditText date = field(
                "تاریخ پرداخت تسهیلات",
                InputType.TYPE_CLASS_TEXT);

        body.addView(text(
                "کارمزد این تسهیلات: " + getFee() + " درصد",
                16, teal, true));

        body.addView(button("ثبت تسهیلات", () -> {
            long memberId = member.selectedId();
            long principalToman = amount(principal);
            long principalRial = tomanToRial(principalToman);

            int installments;
            int months;

            try {
                installments = Integer.parseInt(
                        toEnglishDigits(count.getText().toString().trim()));
                months = Integer.parseInt(
                        toEnglishDigits(interval.getText().toString().trim()));
            } catch (Exception ex) {
                toast("تعداد اقساط و فاصله آن را درست وارد کنید.");
                return;
            }

            String paidAt = date.getText().toString().trim();

            if (memberId < 0) {
                toast("ابتدا یک عضو را جستجو و انتخاب کنید.");
                return;
            }

            if (principalRial <= 0) {
                toast("مبلغ تسهیلات معتبر نیست.");
                return;
            }

            if (installments < 1 || months < 1) {
                toast("تعداد و فاصله اقساط باید بیشتر از صفر باشد.");
                return;
            }

            if (paidAt.isEmpty()) {
                toast("تاریخ پرداخت را وارد کنید.");
                return;
            }

            long result = db.addLoan(
                    memberId,
                    principalRial,
                    installments,
                    months,
                    paidAt,
                    getFee());

            if (result != -1) {
                toast("تسهیلات با موفقیت ثبت شد.");
                showLoans();
            } else {
                toast("ثبت تسهیلات انجام نشد.");
            }
        }));
    }

    private void showTransaction() {
        base("ثبت تراکنش");

        body.addView(text("ثبت دریافت یا پرداخت", 19, navy, true));

        body.addView(text("انتخاب عضو", 14, ink, true));
        MemberSelection member = memberPicker();

        Spinner kind = new Spinner(this);
        String[] kinds = {"دریافت", "پرداخت"};
        ArrayAdapter<String> kindAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, kinds);
        kindAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);
        kind.setAdapter(kindAdapter);
        body.addView(kind);

        Spinner category = new Spinner(this);
        String[] categories = {
                "سهم عضویت ماهانه",
                "پرداخت قسط تسهیلات",
                "تسویه کامل حساب عضو",
                "عودت مانده سهام عضویت",
                "سایر موارد"
        };

        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, categories);
        categoryAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);
        category.setAdapter(categoryAdapter);
        body.addView(category);

        EditText value = field(
                "مبلغ به تومان",
                InputType.TYPE_CLASS_NUMBER);

        EditText date = field(
                "تاریخ تراکنش",
                InputType.TYPE_CLASS_TEXT);

        EditText note = field(
                "توضیحات (اختیاری)",
                InputType.TYPE_CLASS_TEXT);

        body.addView(button("ذخیره تراکنش", () -> {
            long memberId = member.selectedId();
            long toman = amount(value);
            long rial = tomanToRial(toman);

            String happenedAt = date.getText().toString().trim();
            String description = note.getText().toString().trim();

            if (memberId < 0) {
                toast("ابتدا عضو را انتخاب کنید.");
                return;
            }

            if (rial <= 0) {
                toast("مبلغ تراکنش معتبر نیست.");
                return;
            }

            if (happenedAt.isEmpty()) {
                toast("تاریخ تراکنش را وارد کنید.");
                return;
            }

            long result = db.addTransaction(
                    memberId,
                    kind.getSelectedItem().toString(),
                    category.getSelectedItem().toString(),
                    rial,
                    happenedAt,
                    description);

            if (result != -1) {
                toast("تراکنش با موفقیت ثبت شد.");
                showTransactions();
            } else {
                toast("ثبت تراکنش انجام نشد.");
            }
        }));
    }

    private void showLoans() {
        base("فهرست تسهیلات");

        try (Cursor c = db.getLoans()) {
            if (c.getCount() == 0) {
                body.addView(text(
                        "هنوز تسهیلاتی ثبت نشده است.",
                        15, ink, false));
            }

            while (c.moveToNext()) {
                String name = c.getString(1) + " " + c.getString(2);
                long principal = c.getLong(3) / 10;
                int count = c.getInt(4);
                String date = c.getString(5);
                String status = c.getString(6);
                double fee = c.getDouble(7);

                String item = name
                        + "\nمبلغ: " + String.format(Locale.US, "%,d", principal)
                        + " تومان"
                        + "\nتعداد اقساط: " + count
                        + "\nکارمزد ثبت‌شده: " + fee + "٪"
                        + "\nتاریخ پرداخت: " + date
                        + "\nوضعیت: " + status;

                TextView view = text(item, 15, ink, true);
                view.setBackgroundColor(Color.WHITE);
                view.setPadding(16, 18, 16, 18);

               LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(-1, -2);
                lp.setMargins(0, 8, 0, 8);

                results.addView(view, lp);
            }
        }

        body.addView(button("＋ ثبت تراکنش جدید",
                this::showTransaction));

        body.addView(button("بازگشت به داشبورد",
                this::showDashboard));
    }
}
