package ir.sandogh.manager;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import java.util.*;

public class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL="fund_reminders";
    static final String TITLE="یادآوری صندوق";
    static final String LOAN="با سلام؛\nموعد پرداخت قسط تسهیلات شما به مبلغ %s تومان، فردا مورخ %s می‌باشد.\nلطفاً نسبت به پرداخت به‌موقع قسط اقدام فرمایید.\n\nبا سپاس";
    static final String MONTH="با سلام؛\nموعد پرداخت سهم ماهانه شما، از ۲۵م هر ماه لغایت پنجم ماه بعد می‌باشد.\nلطفاً نسبت به پرداخت به‌موقع آن، اقدام فرمایید.\n\nبا سپاس";
    static String digits(String s) { return s.replace('0','۰').replace('1','۱').replace('2','۲').replace('3','۳').replace('4','۴').replace('5','۵').replace('6','۶').replace('7','۷').replace('8','۸').replace('9','۹'); }
    static int[] breaks={-61,9,38,199,426,686,756,818,1111,1181,1210,1635,2060,2097,2192,2262,2324,2394,2456,3178};
    static Calendar start(int jy) {
        int gy=jy+621,jp=breaks[0],lj=-14,jump=0;
        for(int i=1;i<breaks.length;i++){int jm=breaks[i];jump=jm-jp;if(jy<jm)break;lj+=(jump/33)*8+(jump%33)/4;jp=jm;}
        int n=jy-jp;lj+=(n/33)*8+((n%33)+3)/4;if(jump%33==4&&jump-n==4)lj++;
        int lg=gy/4-((gy/100+1)*3)/4-150;
        return new GregorianCalendar(gy,Calendar.MARCH,20+lj-lg);
    }
    static int[] persian(Calendar date) {
        Calendar d=new GregorianCalendar(date.get(Calendar.YEAR),date.get(Calendar.MONTH),date.get(Calendar.DAY_OF_MONTH));
        int y=d.get(Calendar.YEAR)-621; Calendar s=start(y);if(d.before(s)){y--;s=start(y);}
        int n=(int)Math.round((d.getTimeInMillis()-s.getTimeInMillis())/86400000.0);
        return new int[]{y,n<186?n/31+1:(n-186)/30+7,n<186?n%31+1:(n-186)%30+1};
    }
    static String date(int y,int m,int d){return digits(String.format(Locale.US,"%04d/%02d/%02d",y,m,d));}
    static int[] parse(String s){try{StringBuilder b=new StringBuilder();for(char c:s.toCharArray()){int v=Character.digit(c,10);b.append(v>=0?(char)('0'+v):c);}String[] p=b.toString().trim().split("[/-]");return new int[]{Integer.parseInt(p[0]),Integer.parseInt(p[1]),Integer.parseInt(p[2])};}catch(Exception e){return null;}}
    static int[] due(int[] p,int months) {
        int total=p[0]*12+p[1]-1+months,y=total/12,m=total%12+1;
        int max=m<=6?31:m<=11?30:(start(y+1).getTimeInMillis()-start(y).getTimeInMillis()>365L*86400000+3600000?30:29);
        return new int[]{y,m,Math.min(p[2],max)};
    }
    static boolean same(int[] a,int[] b){return a[0]==b[0]&&a[1]==b[1]&&a[2]==b[2];}
    public static void start(Context c) {
        if(Build.VERSION.SDK_INT>=26) {
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,TITLE,NotificationManager.IMPORTANCE_DEFAULT));
        }
        schedule(c);
    }
    static void schedule(Context c) {
        Calendar t=Calendar.getInstance();t.set(Calendar.HOUR_OF_DAY,15);t.set(Calendar.MINUTE,0);t.set(Calendar.SECOND,0);t.set(Calendar.MILLISECOND,0);
        if(t.getTimeInMillis()<=System.currentTimeMillis())t.add(Calendar.DAY_OF_YEAR,1);
        Intent i=new Intent(c,ReminderReceiver.class);
        PendingIntent pi=PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(Build.VERSION.SDK_INT<31||a.canScheduleExactAlarms()) {
            try{a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,t.getTimeInMillis(),pi);return;}catch(SecurityException ignored){}
        }
        a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,t.getTimeInMillis(),pi);
    }
    @Override public void onReceive(Context c,Intent intent) {
        start(c);
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))return;
        try { check(c); } catch(Exception ignored) {}
    }
    static void check(Context c) {
        Calendar tomorrow=Calendar.getInstance();int[] today=persian(tomorrow);tomorrow.add(Calendar.DAY_OF_YEAR,1);int[] next=persian(tomorrow);
        SharedPreferences reg=c.getSharedPreferences("fund_registry",0);
        String file=reg.getString("active","sandogh_local.db");
        String name=reg.getString("name_"+file,"صندوق مهر و همبستگی قشم");
        DatabaseHelper db=new DatabaseHelper(c,file);
        try {
            if(today[2]==24) try(Cursor cur=db.getReadableDatabase().rawQuery("SELECT id,mobile FROM members WHERE active=1",null)){
                while(cur.moveToNext()) notifySms(c,"monthly:"+file+":"+cur.getLong(0),cur.getString(1),"عضو محترم "+name+"\n\n"+MONTH);
            }
            try(Cursor members=db.getReadableDatabase().rawQuery("SELECT id,mobile,first_name,last_name FROM members WHERE active=1",null)){
                while(members.moveToNext()){
                    long id=members.getLong(0),paid=0;
                    try(Cursor tx=db.getReadableDatabase().rawQuery("SELECT COALESCE(SUM(amount_rial),0) FROM transactions WHERE member_id=? AND kind='دریافت' AND category='پرداخت قسط تسهیلات' AND status='ACTIVE'",new String[]{""+id})){if(tx.moveToFirst())paid=tx.getLong(0);}
                    try(Cursor loans=db.getReadableDatabase().rawQuery("SELECT id,principal_rial,installment_count,paid_at,interval_months,guarantor_id FROM loans WHERE member_id=? AND status='ACTIVE' ORDER BY paid_at,id",new String[]{""+id})){
                        while(loans.moveToNext()){
                            long principal=loans.getLong(1);int n=loans.getInt(2),interval=loans.getInt(4);int[] p=parse(loans.getString(3));if(n<=0||interval<=0)continue;
                            long base=principal/n,rem=principal%n;
                            for(int k=1;k<=n;k++){
                                long amount=base+(k<=rem?1:0),covered=Math.min(paid,amount);paid-=covered;
                                if(p!=null&&covered<amount){
                                    int[] installmentDate=due(p,k*interval);
                                    if(same(installmentDate,next)){
                                        String msg="عضو محترم "+name+"\n\n"+String.format(Locale.US,LOAN,digits(String.format(Locale.US,"%,d",(amount-covered)/10)),date(next[0],next[1],next[2]));
                                        notifySms(c,"loan:"+file+":"+loans.getLong(0)+":"+k,members.getString(1),msg);
                                    }
                                    if(compareDate(installmentDate,today)<0&&!loans.isNull(5)){
                                        String borrower=(members.getString(2)+" "+members.getString(3)).trim();
                                        notifyGuarantorSms(c,db,file,loans.getLong(5),loans.getLong(0),k,borrower,amount-covered,date(installmentDate[0],installmentDate[1],installmentDate[2]),name);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } finally {db.close();}
    }
    static int compareDate(int[] a,int[] b){
        for(int i=0;i<3;i++){if(a[i]<b[i])return -1;if(a[i]>b[i])return 1;}
        return 0;
    }
    static void notifyGuarantorSms(Context c,DatabaseHelper db,String file,long guarantor,long loan,int installment,String borrower,long amountRial,String dueDate,String fundName){
        SharedPreferences prefs=c.getSharedPreferences("guarantor_sms_reminders",0);
        String key=file+":"+loan+":"+installment;
        HashSet<String> done=new HashSet<>(prefs.getStringSet("done",new HashSet<String>()));
        if(done.contains(key))return;
        String phone=null;
        try(Cursor g=db.getReadableDatabase().rawQuery("SELECT mobile FROM members WHERE id=? AND active=1",new String[]{String.valueOf(guarantor)})){if(g.moveToFirst())phone=g.getString(0);}
        if(phone==null||phone.trim().isEmpty())return;
        String msg=fundName+"\n\nضامن گرامی، قسط وام آقای/خانم "+borrower+" به مبلغ "+digits(String.format(Locale.US,"%,d",amountRial))+" ریال، با سررسید "+dueDate+"، بیش از ۲۴ ساعت است که پرداخت نشده است.\nلطفاً موضوع را پیگیری فرمایید.";
        if(msg.codePointCount(0,msg.length())>201){
            String shortName=borrower;
            while(!shortName.isEmpty()&&msg.codePointCount(0,msg.length())>201){
                shortName=shortName.substring(0,shortName.length()-1).trim();
                msg=fundName+"\n\nضامن گرامی، قسط وام آقای/خانم "+shortName+" به مبلغ "+digits(String.format(Locale.US,"%,d",amountRial))+" ریال، با سررسید "+dueDate+"، بیش از ۲۴ ساعت است که پرداخت نشده است.\nلطفاً موضوع را پیگیری فرمایید.";
            }
        }
        if(msg.codePointCount(0,msg.length())>201)return;
        if(notifySms(c,"guarantor:"+key,phone,msg)){done.add(key);prefs.edit().putStringSet("done",done).commit();}
    }
    static boolean notifySms(Context c,String key,String phone,String msg){
        if(phone==null||phone.trim().isEmpty())return false;
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)return false;
        int id=key.hashCode();
        Intent sms=new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",phone,null));sms.putExtra("sms_body",msg);
        PendingIntent pi=PendingIntent.getActivity(c,id,sms,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,CHANNEL):new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle(TITLE).setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg)).setContentIntent(pi).setAutoCancel(true);
        nm.notify(id,b.build());return true;
    }
}
