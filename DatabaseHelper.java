
package ir.sandogh.manager;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "sandogh_local.db";
    private static final int DB_VERSION = 1;

    public DatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {

        db.execSQL(
                "CREATE TABLE members (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "national_id TEXT NOT NULL UNIQUE," +
                        "first_name TEXT NOT NULL," +
                        "last_name TEXT NOT NULL," +
                        "mobile TEXT," +
                        "joined_at TEXT NOT NULL," +
                        "active INTEGER NOT NULL DEFAULT 1," +
                        "created_at TEXT NOT NULL," +
                        "updated_at TEXT NOT NULL)"
        );

        db.execSQL(
                "CREATE TABLE transactions (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "member_id INTEGER," +
                        "kind TEXT NOT NULL," +
                        "category TEXT NOT NULL," +
                        "amount_rial INTEGER NOT NULL," +
                        "happened_at TEXT NOT NULL," +
                        "tracking_code TEXT," +
                        "note TEXT," +
                        "status TEXT NOT NULL DEFAULT 'ACTIVE'," +
                        "created_at TEXT NOT NULL," +
                        "updated_at TEXT NOT NULL," +
                        "FOREIGN KEY(member_id) REFERENCES members(id))"
        );

        db.execSQL(
                "CREATE TABLE loans (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "member_id INTEGER NOT NULL," +
                        "principal_rial INTEGER NOT NULL," +
                        "fee_percent REAL NOT NULL DEFAULT 3," +
                        "paid_at TEXT NOT NULL," +
                        "installment_count INTEGER NOT NULL," +
                        "interval_months INTEGER NOT NULL DEFAULT 1," +
                        "status TEXT NOT NULL DEFAULT 'ACTIVE'," +
                        "created_at TEXT NOT NULL," +
                        "updated_at TEXT NOT NULL," +
                        "FOREIGN KEY(member_id) REFERENCES members(id))"
        );

        db.execSQL(
                "CREATE TABLE audit_log (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "table_name TEXT NOT NULL," +
                        "record_id INTEGER NOT NULL," +
                        "action TEXT NOT NULL," +
                        "before_json TEXT," +
                        "after_json TEXT," +
                        "reason TEXT," +
                        "changed_at TEXT NOT NULL)"
        );

        db.execSQL(
                "CREATE INDEX idx_members_name " +
                        "ON members(last_name, first_name)"
        );

        db.execSQL(
                "CREATE INDEX idx_transactions_member_date " +
                        "ON transactions(member_id, happened_at)"
        );
    }

    @Override
    public void onUpgrade(
            SQLiteDatabase db,
            int oldVersion,
            int newVersion) {
        // ساختار فعلی برای این نسخه حفظ می‌شود.
    }

    public boolean addMember(
            String nationalId,
            String first,
            String last,
            String mobile,
            String joinedAt) {

        SQLiteDatabase db = getWritableDatabase();

        ContentValues v = new ContentValues();

        String now = java.time.Instant.now().toString();

        v.put("national_id", nationalId);
        v.put("first_name", first);
        v.put("last_name", last);
        v.put("mobile", mobile);
        v.put("joined_at", joinedAt);
        v.put("created_at", now);
        v.put("updated_at", now);

        return db.insert("members", null, v) != -1;
    }

    public Cursor getMembers(String query) {

        String q = "%" + (query == null ? "" : query.trim()) + "%";

        return getReadableDatabase().rawQuery(
                "SELECT id,national_id,first_name,last_name,mobile,active " +
                        "FROM members " +
                        "WHERE national_id LIKE ? " +
                        "OR first_name LIKE ? " +
                        "OR last_name LIKE ? " +
                        "OR mobile LIKE ? " +
                        "ORDER BY last_name,first_name",
                new String[]{q, q, q, q}
        );
    }

    public int getMemberCount() {

        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM members WHERE active=1",
                null)) {

            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public long getActiveLoanCount() {

        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM loans WHERE status='ACTIVE'",
                null)) {

            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    public long addLoan(
            long memberId,
            long principal,
            int count,
            int interval,
            String date,
            double feePercent) {

        ContentValues v = new ContentValues();

        String now = java.time.Instant.now().toString();

        v.put("member_id", memberId);
        v.put("principal_rial", principal);
        v.put("fee_percent", feePercent);
        v.put("installment_count", count);
        v.put("interval_months", interval);
        v.put("paid_at", date);
        v.put("created_at", now);
        v.put("updated_at", now);

        return getWritableDatabase().insert("loans", null, v);
    }

    public long addTransaction(
            long memberId,
            String kind,
            String category,
            long amount,
            String date,
            String note) {

        ContentValues v = new ContentValues();

        String now = java.time.Instant.now().toString();

        v.put("member_id", memberId);
        v.put("kind", kind);
        v.put("category", category);
        v.put("amount_rial", amount);
        v.put("happened_at", date);
        v.put("note", note);
        v.put("created_at", now);
        v.put("updated_at", now);

        return getWritableDatabase().insert(
                "transactions", null, v);
    }

    public Cursor getLoans() {

        return getReadableDatabase().rawQuery(
                "SELECT " +
                        "l.id," +
                        "m.first_name," +
                        "m.last_name," +
                        "l.principal_rial," +
                        "l.installment_count," +
                        "l.paid_at," +
                        "l.status," +
                        "l.fee_percent " +
                        "FROM loans l " +
                        "JOIN members m ON m.id=l.member_id " +
                        "ORDER BY l.id DESC",
                null
        );
    }

    public Cursor getTransactions() {

        return getReadableDatabase().rawQuery(
                "SELECT " +
                        "t.id," +
                        "m.first_name," +
                        "m.last_name," +
                        "t.kind," +
                        "t.category," +
                        "t.amount_rial," +
                        "t.happened_at " +
                        "FROM transactions t " +
                        "JOIN members m ON m.id=t.member_id " +
                        "ORDER BY t.id DESC",
                null
        );
    }
}
