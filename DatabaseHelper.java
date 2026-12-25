package ir.sandogh.manager;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class DatabaseHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "sandogh_local.db";
    private static final int DB_VERSION = 8;

    public DatabaseHelper(Context context) {
        this(context, DB_NAME);
    }

    public DatabaseHelper(Context context, String name) {
        super(context, name, null, DB_VERSION);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE members (id INTEGER PRIMARY KEY AUTOINCREMENT, national_id TEXT NOT NULL UNIQUE, first_name TEXT NOT NULL, last_name TEXT NOT NULL, mobile TEXT, joined_at TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, created_at TEXT NOT NULL, updated_at TEXT NOT NULL, member_type TEXT NOT NULL DEFAULT 'MAIN', introducer_member_id INTEGER, relationship TEXT, relationship_note TEXT)");
        db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, member_id INTEGER, kind TEXT NOT NULL, category TEXT NOT NULL, amount_rial INTEGER NOT NULL, happened_at TEXT NOT NULL, tracking_code TEXT, note TEXT, status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TEXT NOT NULL, updated_at TEXT NOT NULL, FOREIGN KEY(member_id) REFERENCES members(id))");
        db.execSQL("CREATE TABLE loans (id INTEGER PRIMARY KEY AUTOINCREMENT, member_id INTEGER NOT NULL, principal_rial INTEGER NOT NULL, fee_percent REAL NOT NULL DEFAULT 3, paid_at TEXT NOT NULL, installment_count INTEGER NOT NULL, interval_months INTEGER NOT NULL DEFAULT 1, status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TEXT NOT NULL, updated_at TEXT NOT NULL, FOREIGN KEY(member_id) REFERENCES members(id))");
        db.execSQL("CREATE TABLE audit_log (id INTEGER PRIMARY KEY AUTOINCREMENT, table_name TEXT NOT NULL, record_id INTEGER NOT NULL, action TEXT NOT NULL, before_json TEXT, after_json TEXT, reason TEXT, changed_at TEXT NOT NULL)");
        db.execSQL("CREATE TABLE contribution_rates (id INTEGER PRIMARY KEY AUTOINCREMENT, member_id INTEGER NOT NULL, amount_toman INTEGER NOT NULL, effective_from TEXT NOT NULL, created_at TEXT NOT NULL, FOREIGN KEY(member_id) REFERENCES members(id))");
        createReceipts(db);
        createEmergency(db);
        createDocuments(db);
        db.execSQL("ALTER TABLE loans ADD COLUMN guarantor_id INTEGER REFERENCES members(id)");
        db.execSQL("CREATE INDEX idx_loan_guarantor ON loans(guarantor_id,status)");
        db.execSQL("CREATE INDEX idx_members_name ON members(last_name, first_name)");
        db.execSQL("CREATE INDEX idx_transactions_member_date ON transactions(member_id, happened_at)");
        db.execSQL("CREATE INDEX idx_contribution_member_date ON contribution_rates(member_id, effective_from)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 8) {
            addColumnIfMissing(db, "members", "member_type", "TEXT NOT NULL DEFAULT 'MAIN'");
            addColumnIfMissing(db, "members", "introducer_member_id", "INTEGER");
            addColumnIfMissing(db, "members", "relationship", "TEXT");
            addColumnIfMissing(db, "members", "relationship_note", "TEXT");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_members_introducer ON members(introducer_member_id)");
        }
        if (oldVersion < 7) {
            boolean found=false;
            try(Cursor c=db.rawQuery("PRAGMA table_info(transactions)",null)) {
                while(c.moveToNext()) if("tracking_code".equals(c.getString(1))) found=true;
            }
            if(!found) db.execSQL("ALTER TABLE transactions ADD COLUMN tracking_code TEXT");
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE loans ADD COLUMN guarantor_id INTEGER REFERENCES members(id)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_loan_guarantor ON loans(guarantor_id,status)");
        }
        if (oldVersion < 5) createDocuments(db);
        if (oldVersion < 4) createEmergency(db);
        if (oldVersion < 3) createReceipts(db);
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS contribution_rates (id INTEGER PRIMARY KEY AUTOINCREMENT, member_id INTEGER NOT NULL, amount_toman INTEGER NOT NULL, effective_from TEXT NOT NULL, created_at TEXT NOT NULL, FOREIGN KEY(member_id) REFERENCES members(id))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_contribution_member_date ON contribution_rates(member_id, effective_from)");
        }
    }

    private void addColumnIfMissing(SQLiteDatabase db,String table,String column,String definition) {
        boolean found=false;
        try(Cursor c=db.rawQuery("PRAGMA table_info("+table+")",null)) { while(c.moveToNext()) if(column.equals(c.getString(1))) found=true; }
        if(!found) db.execSQL("ALTER TABLE "+table+" ADD COLUMN "+column+" "+definition);
    }
    private void createDocuments(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS documents (type TEXT NOT NULL, record_id INTEGER NOT NULL, filename TEXT NOT NULL, data BLOB NOT NULL, PRIMARY KEY(type,record_id))");
    }
    public void saveDocument(String type,long id,String filename,byte[] data) {
        ContentValues v=new ContentValues(); v.put("type",type); v.put("record_id",id);
        v.put("filename",filename); v.put("data",data);
        getWritableDatabase().insertOrThrow("documents",null,v);
    }
    public Cursor document(String type,long id) {
        return getReadableDatabase().rawQuery("SELECT filename,data FROM documents WHERE type=? AND record_id=?",new String[]{type,String.valueOf(id)});
    }
    public boolean replaceDocument(String type,long id,String filename,byte[] data) {
        if(filename==null || filename.trim().isEmpty() || data==null) return false;
        ContentValues v=new ContentValues(); v.put("type",type); v.put("record_id",id);
        v.put("filename",filename); v.put("data",data);
        return getWritableDatabase().insertWithOnConflict("documents",null,v,SQLiteDatabase.CONFLICT_REPLACE)>=0;
    }
    public boolean deleteDocument(String type,long id) {
        return getWritableDatabase().delete("documents","type=? AND record_id=?",
            new String[]{type,String.valueOf(id)})>0;
    }
    private void createEmergency(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS emergency_points (id INTEGER PRIMARY KEY AUTOINCREMENT, recipient TEXT NOT NULL, points INTEGER NOT NULL, happened_at TEXT NOT NULL, note TEXT, created_at TEXT NOT NULL)");
    }
    public long addEmergency(String recipient, long points, String date, String note) {
        ContentValues v=new ContentValues();
        v.put("recipient",recipient); v.put("points",points); v.put("happened_at",date);
        v.put("note",note); v.put("created_at",now());
        return getWritableDatabase().insertOrThrow("emergency_points",null,v);
    }
    public Cursor emergencyRecords() {
        return getReadableDatabase().rawQuery("SELECT recipient,points,happened_at,note,id FROM emergency_points ORDER BY happened_at DESC,id DESC",null);
    }

    private void createReceipts(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS receipts (transaction_id INTEGER PRIMARY KEY, filename TEXT NOT NULL, data BLOB NOT NULL)");
    }
    public void saveReceipt(long id, String filename, byte[] data) {
        ContentValues v=new ContentValues(); v.put("transaction_id",id); v.put("filename",filename); v.put("data",data);
        getWritableDatabase().insertOrThrow("receipts",null,v);
    }
    public Cursor receipt(long id) {
        return getReadableDatabase().rawQuery("SELECT filename,data FROM receipts WHERE transaction_id=?",new String[]{String.valueOf(id)});
    }
    public Cursor reportTransactions(long member) {
        return getReadableDatabase().rawQuery("SELECT m.first_name,m.last_name,t.kind,t.category,t.amount_rial,t.happened_at,t.note,t.id FROM transactions t JOIN members m ON m.id=t.member_id WHERE (CAST(? AS INTEGER) < 0 OR t.member_id=?) ORDER BY t.happened_at,t.id",new String[]{String.valueOf(member),String.valueOf(member)});
    }
    public Cursor reportLoans(long member) {
        return getReadableDatabase().rawQuery("SELECT m.first_name,m.last_name,l.principal_rial,l.installment_count,l.paid_at,l.status,l.fee_percent FROM loans l JOIN members m ON m.id=l.member_id WHERE (CAST(? AS INTEGER) < 0 OR l.member_id=?) ORDER BY l.paid_at",new String[]{String.valueOf(member),String.valueOf(member)});
    }

    private String now() { return java.time.Instant.now().toString(); }

    public boolean addMember(String nationalId, String first, String last, String mobile, String joinedAt) {
        return addMember(nationalId, first, last, mobile, joinedAt, 0);
    }

    public boolean addMember(String nationalId, String first, String last, String mobile,
                             String joinedAt, long initialContributionToman) {
        return addMember(nationalId, first, last, mobile, joinedAt, initialContributionToman, null, null);
    }

    public boolean addMember(String nationalId, String first, String last, String mobile,
                             String joinedAt, long initialContributionToman,
                             String documentName, byte[] documentData) {
        return addMember(nationalId,first,last,mobile,joinedAt,initialContributionToman,documentName,documentData,"MAIN",0,"","");
    }
    public boolean addMember(String nationalId, String first, String last, String mobile,
                             String joinedAt, long initialContributionToman,
                             String documentName, byte[] documentData,String memberType,long introducerId,String relationship,String relationshipNote) {
        if("SUB".equals(memberType) && (introducerId<=0 || relationship==null || relationship.trim().isEmpty())) return false;
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            String timestamp = now();
            v.put("national_id", nationalId);
            v.put("first_name", first);
            v.put("last_name", last);
            v.put("mobile", mobile);
            v.put("joined_at", joinedAt);
            v.put("member_type", "SUB".equals(memberType)?"SUB":"MAIN");
            if("SUB".equals(memberType)) { v.put("introducer_member_id",introducerId); v.put("relationship",relationship); v.put("relationship_note",relationshipNote==null?"":relationshipNote); }
            else { v.putNull("introducer_member_id"); v.putNull("relationship"); v.putNull("relationship_note"); }
            v.put("created_at", timestamp);
            v.put("updated_at", timestamp);
            long memberId = database.insertOrThrow("members", null, v);
            if (documentName != null && !documentName.trim().isEmpty() && documentData != null) {
                ContentValues document = new ContentValues();
                document.put("type", "member");
                document.put("record_id", memberId);
                document.put("filename", documentName);
                document.put("data", documentData);
                database.insertOrThrow("documents", null, document);
            }
            if (initialContributionToman > 0) {
                ContentValues rate = new ContentValues();
                rate.put("member_id", memberId);
                rate.put("amount_toman", initialContributionToman);
                rate.put("effective_from", joinedAt.equals("ثبت نشده") ? "0000/00/00" : joinedAt);
                rate.put("created_at", timestamp);
                database.insertOrThrow("contribution_rates", null, rate);
            }
            database.setTransactionSuccessful();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            database.endTransaction();
        }
    }

    public Cursor getMembers(String query) {
        String q = "%" + (query == null ? "" : query.trim()) + "%";
        return getReadableDatabase().rawQuery(
                "SELECT id,national_id,first_name,last_name,mobile,active FROM members " +
                "WHERE national_id LIKE ? OR first_name LIKE ? OR last_name LIKE ? OR mobile LIKE ? " +
                "ORDER BY last_name,first_name", new String[]{q, q, q, q});
    }

    public Cursor getMember(long memberId) {
        return getReadableDatabase().rawQuery(
                "SELECT id,national_id,first_name,last_name,mobile,joined_at,active,member_type,introducer_member_id,relationship,relationship_note FROM members WHERE id=?",
                new String[]{String.valueOf(memberId)});
    }
    public boolean isMainMember(long id) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT member_type FROM members WHERE id=? AND active=1",new String[]{String.valueOf(id)})) { return c.moveToFirst() && "MAIN".equals(c.getString(0)); }
    }
    public Cursor memberFamily(long id) {
        return getReadableDatabase().rawQuery("SELECT m.member_type,m.relationship,m.relationship_note,i.first_name,i.last_name,i.national_id,i.id FROM members m LEFT JOIN members i ON i.id=m.introducer_member_id WHERE m.id=?",new String[]{String.valueOf(id)});
    }

    public int getMemberCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM members WHERE active=1", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public long getActiveLoanCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM loans WHERE status='ACTIVE'", null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    public long getCurrentContribution(long memberId) {
        return getCurrentContribution(memberId,"9999/12/31");
    }

    public long getCurrentContribution(long memberId,String asOfDate) {
        if(asOfDate==null || !asOfDate.matches("[0-9]{4}/[0-9]{2}/[0-9]{2}")) return 0;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT amount_toman FROM contribution_rates WHERE member_id=? AND effective_from<=? " +
                "ORDER BY effective_from DESC,id DESC LIMIT 1",
                new String[]{String.valueOf(memberId),asOfDate})) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    public Cursor getContributionHistory(long memberId) {
        return getReadableDatabase().rawQuery(
                "SELECT id,amount_toman,effective_from FROM contribution_rates " +
                "WHERE member_id=? ORDER BY effective_from DESC,id DESC",
                new String[]{String.valueOf(memberId)});
    }

    private boolean activeMemberExists(long memberId) {
        try(Cursor c=getReadableDatabase().rawQuery(
                "SELECT 1 FROM members WHERE id=? AND active=1 LIMIT 1",
                new String[]{String.valueOf(memberId)})) {
            return c.moveToFirst();
        }
    }

    private boolean validDateShape(String date) {
        return date!=null && date.matches("[0-9]{4}/(0[1-9]|1[0-2])/(0[1-9]|[12][0-9]|3[01])");
    }

    public boolean addContributionRate(long memberId, long amountToman, String effectiveFrom) {
        if(amountToman<=0 || !validDateShape(effectiveFrom) || !activeMemberExists(memberId)) return false;
        SQLiteDatabase database=getWritableDatabase();
        try(Cursor member=database.rawQuery("SELECT joined_at FROM members WHERE id=?",
                new String[]{String.valueOf(memberId)})) {
            if(!member.moveToFirst()) return false;
            String joinedAt=member.getString(0);
            if(validDateShape(joinedAt) && effectiveFrom.compareTo(joinedAt)<0) return false;
        }
        try(Cursor c=database.rawQuery(
                "SELECT effective_from FROM contribution_rates WHERE member_id=? " +
                "ORDER BY effective_from DESC,id DESC LIMIT 1",
                new String[]{String.valueOf(memberId)})) {
            if(c.moveToFirst() && effectiveFrom.compareTo(c.getString(0))<0) return false;
        }
        ContentValues v=new ContentValues();
        v.put("member_id",memberId);
        v.put("amount_toman",amountToman);
        v.put("effective_from",effectiveFrom);
        v.put("created_at",now());
        return database.insert("contribution_rates",null,v)!=-1;
    }

    public long loanGuarantor(long loan) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT guarantor_id FROM loans WHERE id=?",new String[]{String.valueOf(loan)})) {
            return c.moveToFirst() && !c.isNull(0) ? c.getLong(0) : -1;
        }
    }
    // Repayments are recorded per member; allocate principal to oldest loans first.
    private String guaranteeStatusSql() {
        return "CASE WHEN l.status<>'ACTIVE' THEN l.status WHEN " +
            "COALESCE((SELECT SUM(t.amount_rial) FROM transactions t WHERE t.member_id=l.member_id AND t.kind='دریافت' AND t.category='پرداخت قسط تسهیلات' AND t.status='ACTIVE'),0) >= " +
            "l.principal_rial+COALESCE((SELECT SUM(p.principal_rial) FROM loans p WHERE p.member_id=l.member_id AND (p.paid_at<l.paid_at OR (p.paid_at=l.paid_at AND p.id<l.id))),0) THEN 'SETTLED' ELSE 'ACTIVE' END";
    }
    public int guaranteeCount(long member,long exclude) {
        String sql="SELECT COUNT(*) FROM loans l WHERE l.guarantor_id=? AND l.id<>? AND ("+guaranteeStatusSql()+")='ACTIVE'";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{String.valueOf(member),String.valueOf(exclude)})) {
            return c.moveToFirst()?c.getInt(0):0;
        }
    }
    private boolean validGuarantor(long guarantor,long borrower,long exclude) {
        return guarantor>0 && guarantor!=borrower && activeMemberExists(guarantor) && isMainMember(guarantor) && guaranteeCount(guarantor,exclude)<3;
    }
    public long addGuaranteedLoan(long member,long principal,int count,int interval,String date,int fee,long guarantor) {
        SQLiteDatabase d=getWritableDatabase(); d.beginTransaction();
        try {
            if(!validGuarantor(guarantor,member,-1)) return -1;
            // Match the dashboard's fund balance: all receipts minus all payments and all loan principals.
            long available;
            try(Cursor c=d.rawQuery(
                    "SELECT COALESCE((SELECT SUM(CASE WHEN kind='دریافت' THEN amount_rial ELSE -amount_rial END) FROM transactions),0)" +
                    "-COALESCE((SELECT SUM(principal_rial) FROM loans),0)",null)) {
                available=c.moveToFirst()?c.getLong(0):0;
            }
            if(principal>available) return -2;
            long id=addLoan(member,principal,count,interval,date,fee);
            if(id<0) return -1;
            ContentValues v=new ContentValues(); v.put("guarantor_id",guarantor);
            if(d.update("loans",v,"id=?",new String[]{String.valueOf(id)})!=1) return -1;
            d.setTransactionSuccessful(); return id;
        } finally { d.endTransaction(); }
    }
    public boolean editGuaranteedLoan(long id,long principal,int count,String date,int fee,boolean replace,boolean remove,String filename,byte[] data,long guarantor) {
        SQLiteDatabase d=getWritableDatabase(); d.beginTransaction();
        try {
            long borrower=loanMember(id);
            if(!validGuarantor(guarantor,borrower,id)) return false;
            if(!editLoanWithDocument(id,principal,count,date,fee,replace,remove,filename,data)) return false;
            ContentValues v=new ContentValues(); v.put("guarantor_id",guarantor);
            if(d.update("loans",v,"id=?",new String[]{String.valueOf(id)})!=1) return false;
            d.setTransactionSuccessful(); return true;
        } finally { d.endTransaction(); }
    }
    public Cursor guaranteeReport(long member) {
        return getReadableDatabase().rawQuery("SELECT m.first_name,m.last_name,m.national_id,"+guaranteeStatusSql()+",l.paid_at,l.principal_rial FROM loans l JOIN members m ON m.id=l.member_id WHERE l.guarantor_id=? ORDER BY l.paid_at DESC,l.id DESC",new String[]{String.valueOf(member)});
    }
    public long addLoan(long memberId, long principal, int count, int interval,
                        String date, int feePercent) {
        if(memberId<=0 || principal<=0 || count<1 || count>1200 || interval<1 || interval>120
                || feePercent<0 || feePercent>4 || !validDateShape(date) || !activeMemberExists(memberId)) return -1;
        ContentValues v = new ContentValues();
        String timestamp = now();
        v.put("member_id", memberId);
        v.put("principal_rial", principal);
        v.put("fee_percent", feePercent);
        v.put("installment_count", count);
        v.put("interval_months", interval);
        v.put("paid_at", date);
        v.put("created_at", timestamp);
        v.put("updated_at", timestamp);
        return getWritableDatabase().insert("loans", null, v);
    }

    public long addTransaction(long memberId, String kind, String category,
                               long amount, String date, String note) {
        return addTransaction(memberId,kind,category,amount,date,note,"");
    }
    public long addTransaction(long memberId, String kind, String category,
                               long amount, String date, String note,String tracking) {
        if(memberId<=0 || amount<=0 || !validDateShape(date) || !activeMemberExists(memberId)
                || !("دریافت".equals(kind) || "پرداخت".equals(kind))
                || category==null || category.trim().isEmpty()) return -1;
        ContentValues v = new ContentValues();
        String timestamp = now();
        v.put("member_id", memberId);
        v.put("kind", kind);
        v.put("category", category);
        v.put("amount_rial", amount);
        v.put("happened_at", date);
        v.put("note", note);
        v.put("tracking_code", tracking);
        v.put("created_at", timestamp);
        v.put("updated_at", timestamp);
        return getWritableDatabase().insert("transactions", null, v);
    }

    public Cursor getLoans() {
        return getReadableDatabase().rawQuery(
                "SELECT l.id,m.first_name,m.last_name,l.principal_rial," +
                "l.installment_count,l.paid_at,l.status,l.fee_percent " +
                "FROM loans l JOIN members m ON m.id=l.member_id ORDER BY l.id DESC", null);
    }

    public Cursor getTransactions() {
        return getReadableDatabase().rawQuery(
                "SELECT t.id,m.first_name,m.last_name,t.kind,t.category,t.amount_rial,t.happened_at,t.tracking_code " +
                "FROM transactions t JOIN members m ON m.id=t.member_id ORDER BY t.id DESC", null);
    }

    public boolean updateMember(long id,String national,String first,String last,String mobile) {
        ContentValues v=new ContentValues();
        v.put("national_id",national); v.put("first_name",first); v.put("last_name",last);
        v.put("mobile",mobile); v.put("updated_at",now());
        try { return getWritableDatabase().update("members",v,"id=?",new String[]{String.valueOf(id)})==1; }
        catch(android.database.sqlite.SQLiteException e) { return false; }
    }
    public boolean updateMemberProfile(long id,String national,String first,String last,String mobile,String joined) {
        return updateMemberProfile(id,national,first,last,mobile,joined,"MAIN",0,"","");
    }
    public boolean updateMemberProfile(long id,String national,String first,String last,String mobile,String joined,String memberType,long introducerId,String relationship,String relationshipNote) {
        if("SUB".equals(memberType) && (introducerId<=0 || introducerId==id || relationship==null || relationship.trim().isEmpty())) return false;
        ContentValues v=new ContentValues(); v.put("national_id",national); v.put("first_name",first); v.put("last_name",last); v.put("mobile",mobile); v.put("joined_at",joined); v.put("member_type","SUB".equals(memberType)?"SUB":"MAIN");
        if("SUB".equals(memberType)) { v.put("introducer_member_id",introducerId); v.put("relationship",relationship); v.put("relationship_note",relationshipNote==null?"":relationshipNote); } else { v.putNull("introducer_member_id"); v.putNull("relationship"); v.putNull("relationship_note"); }
        v.put("updated_at",now());
        try { return getWritableDatabase().update("members",v,"id=?",new String[]{String.valueOf(id)})==1; } catch(android.database.sqlite.SQLiteException e) { return false; }
    }
    public boolean setMemberActive(long id,boolean active) {
        ContentValues v=new ContentValues(); v.put("active",active?1:0); v.put("updated_at",now());
        return getWritableDatabase().update("members",v,"id=?",new String[]{String.valueOf(id)})==1;
    }
    public boolean deleteMember(long id) {
        SQLiteDatabase d=getWritableDatabase(); String[] args={String.valueOf(id)};
        d.beginTransaction();
        try {
            for(String table:new String[]{"transactions","loans"}) {
                try(Cursor c=d.rawQuery("SELECT COUNT(*) FROM "+table+" WHERE member_id=?",args)) {
                    if(c.moveToFirst() && c.getLong(0)>0) return false;
                }
            }
            d.delete("contribution_rates","member_id=?",args);
            boolean ok=d.delete("members","id=?",args)==1;
            if(ok) d.setTransactionSuccessful();
            return ok;
        } finally { d.endTransaction(); }
    }

    // Repayments are allocated by member, not by loan. Do not silently reallocate them.
    private boolean hasLoanPayments(SQLiteDatabase d,long member) {
        try(Cursor c=d.rawQuery("SELECT 1 FROM transactions WHERE member_id=? AND kind=? AND category=? LIMIT 1",
                new String[]{String.valueOf(member),"دریافت","پرداخت قسط تسهیلات"})) {
            return c.moveToFirst();
        }
    }
    public long loanMember(long id) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT member_id FROM loans WHERE id=?",new String[]{String.valueOf(id)})) {
            return c.moveToFirst()?c.getLong(0):-1;
        }
    }
    public int loanFee(long id) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT fee_percent FROM loans WHERE id=?",new String[]{String.valueOf(id)})) {
            return c.moveToFirst()?c.getInt(0):3;
        }
    }
    public boolean editLoanWithDocument(long id,long principal,int count,String date,int feePercent,boolean replace,boolean remove,String filename,byte[] data) {
        if(principal<=0 || count<1 || count>1200 || feePercent<0 || feePercent>4 || !validDateShape(date)) return false;
        SQLiteDatabase d=getWritableDatabase(); d.beginTransaction();
        try {
            long member=loanMember(id);
            if(member<0 || hasLoanPayments(d,member)) return false;
            ContentValues v=new ContentValues(); v.put("principal_rial",principal);
            v.put("installment_count",count); v.put("paid_at",date); v.put("fee_percent",feePercent); v.put("updated_at",now());
            if(d.update("loans",v,"id=?",new String[]{String.valueOf(id)})!=1) return false;
            if(remove || replace) d.delete("documents","type=? AND record_id=?",new String[]{"loan",String.valueOf(id)});
            if(replace) saveDocument("loan",id,filename,data);
            d.setTransactionSuccessful(); return true;
        } catch(android.database.sqlite.SQLiteException e) { return false; }
        finally { d.endTransaction(); }
    }
    public boolean changeLoan(long id,long principal,int count,String date,boolean delete) {
        if(!delete && (principal<=0 || count<1 || count>1200 || !validDateShape(date))) return false;
        SQLiteDatabase d=getWritableDatabase();
        d.beginTransaction();
        try {
            long member;
            try(Cursor c=d.rawQuery("SELECT member_id FROM loans WHERE id=?",new String[]{String.valueOf(id)})) {
                if(!c.moveToFirst()) return false;
                member=c.getLong(0);
            }
            if(hasLoanPayments(d,member)) return false;
            String[] args={String.valueOf(id)};
            boolean ok;
            if(delete) {
                d.delete("documents","type=? AND record_id=?",new String[]{"loan",String.valueOf(id)});
                ok=d.delete("loans","id=?",args)==1;
            } else {
                ContentValues v=new ContentValues();
                v.put("principal_rial",principal); v.put("installment_count",count);
                v.put("paid_at",date); v.put("updated_at",now());
                ok=d.update("loans",v,"id=?",args)==1;
            }
            if(ok) d.setTransactionSuccessful();
            return ok;
        } catch(android.database.sqlite.SQLiteException e) { return false; }
        finally { d.endTransaction(); }
    }

    public Cursor transactionForEdit(long id) {
        return getReadableDatabase().rawQuery("SELECT member_id,kind,category,amount_rial,happened_at,note,tracking_code FROM transactions WHERE id=?",new String[]{String.valueOf(id)});
    }
    public boolean editTransaction(long id,long member,String kind,String category,long amount,String date,String note,boolean delete,boolean replace,boolean remove,String filename,byte[] data) {
        return editTransaction(id,member,kind,category,amount,date,note,delete,replace,remove,filename,data,null);
    }
    public boolean editTransaction(long id,long member,String kind,String category,long amount,String date,String note,boolean delete,boolean replace,boolean remove,String filename,byte[] data,String tracking) {
        SQLiteDatabase d=getWritableDatabase(); String[] args={String.valueOf(id)};
        if(!delete && (member<=0 || amount<=0 || !validDateShape(date) || !activeMemberExists(member) || !("دریافت".equals(kind)||"پرداخت".equals(kind)) || category==null || category.trim().isEmpty())) return false;
        d.beginTransaction();
        try {
            if(delete) {
                d.delete("receipts","transaction_id=?",args);
                if(d.delete("transactions","id=?",args)!=1) return false;
            } else {
                ContentValues v=new ContentValues(); v.put("member_id",member); v.put("kind",kind); v.put("category",category);
                v.put("amount_rial",amount); v.put("happened_at",date); v.put("note",note); v.put("updated_at",now());
                if(tracking!=null) v.put("tracking_code",tracking);
                if(d.update("transactions",v,"id=?",args)!=1) return false;
                if(remove || replace) d.delete("receipts","transaction_id=?",args);
                if(replace) saveReceipt(id,filename,data);
            }
            d.setTransactionSuccessful(); return true;
        } catch(android.database.sqlite.SQLiteException e) { return false; }
        finally { d.endTransaction(); }
    }

    public boolean changeEmergency(long id,String recipient,long points,String date,String note,boolean delete,boolean replace,boolean remove,String filename,byte[] data) {
        if(!delete && (recipient==null || recipient.trim().isEmpty() || points<=0 || !validDateShape(date))) return false;
        SQLiteDatabase d=getWritableDatabase(); String[] args={String.valueOf(id)};
        d.beginTransaction();
        try {
            if(delete) {
                d.delete("documents","type=? AND record_id=?",new String[]{"emergency",String.valueOf(id)});
                if(d.delete("emergency_points","id=?",args)!=1) return false;
            } else {
                ContentValues v=new ContentValues(); v.put("recipient",recipient); v.put("points",points); v.put("happened_at",date); v.put("note",note);
                if(d.update("emergency_points",v,"id=?",args)!=1) return false;
                if(remove || replace) d.delete("documents","type=? AND record_id=?",new String[]{"emergency",String.valueOf(id)});
                if(replace) saveDocument("emergency",id,filename,data);
            }
            d.setTransactionSuccessful(); return true;
        } catch(android.database.sqlite.SQLiteException e) { return false; }
        finally { d.endTransaction(); }
    }
}
