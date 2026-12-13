package com.example.myapplication;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.database.DatabaseReference;

public class MainActivity extends AppCompatActivity {

    private String key, name, job, phone,site;
    public Button btnCreate;
    public EditText etName, etJob, etPhone, etSite;
    private String editKey = null;

    public  static final String CHANNEL_ID   = "cards_channel";   // מזהה הערוץ. פנימי, המשתמש לא רואה אותו
    private static final int    NOTIF_ID     = 201;               // מזהה ההתראה. אותו מספר = אותה התראה
    private static final int    PERM_REQUEST = 1001;              // מזהה בקשת ההרשאה

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etName = findViewById(R.id.etName);
        etJob = findViewById(R.id.etJob);
        etPhone = findViewById(R.id.etPhone);
        etSite = findViewById(R.id.etSite);
        btnCreate = findViewById(R.id.btnCreate); // חובה כדי שהכפתור לא יהיה null

        // TODO 11: פתחו אותנו מ"ערוך". נמלא את השדות, נשנה כיתוב כפתור וכותרת
        editKey = getIntent().getStringExtra("key");
        if (editKey != null) {
            etName.setText(getIntent().getStringExtra("name"));
            etJob.setText(getIntent().getStringExtra("job"));
            etPhone.setText(getIntent().getStringExtra("phone"));
            etSite.setText(getIntent().getStringExtra("site"));

            btnCreate.setText("שמור שינויים");
            setTitle("עריכת כרטיס");
        }

        btnCreate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveCard();          // כל העבודה עברה למתודה אחת
            }
        });

        findViewById(R.id.btnAbout).setOnClickListener(v -> startActivity(new Intent(MainActivity.this, AboutActivity.class)));

        createNotificationChannel();     // שלב 1: הערוץ נוצר
        askNotificationPermission();     // שלב 2: הדיאלוג קופץ
    }

    private void saveCard() {
        String name  = etName.getText().toString().trim();
        String job   = etJob.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();
        String site  = etSite.getText().toString().trim();

        if (name.isEmpty()) {
            Toast.makeText(this, "חובה למלא שם", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!FirebaseConfig.isConfigured()) {
            Toast.makeText(this, "חסרים ערכים ב-FirebaseConfig.java", Toast.LENGTH_LONG).show();
            return;
        }

        final Card card = new Card(name, job, phone, site);
        DatabaseReference ref = CardsDb.cards(this);

        if (editKey == null) {
            // ===== הוספה (Create) =====
            String key = ref.push().getKey();
            card.setKey(key);
            ref.child(key).setValue(card)
                    .addOnSuccessListener(new OnSuccessListener<Void>() {
                        @Override
                        public void onSuccess(Void unused) {
                            Toast.makeText(MainActivity.this, "נשמר בענן", Toast.LENGTH_SHORT).show();
                            notifyCardSaved(card);   // TODO 7: שולחים התראה על הכרטיס שנשמר
                            clearForm();
                            openCard(card);
                        }
                    })
                    .addOnFailureListener(new OnFailureListener() {
                        @Override
                        public void onFailure(@NonNull Exception e) {
                            Toast.makeText(MainActivity.this, "השמירה נכשלה: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });

        } else {
            // ===== עדכון (Update) =====
            // לוודא שהכרטיס שומר על ה-Key המקורי שלו לפני שמעלים אותו חזרה
            card.setKey(editKey);

            // מעדכנים את ארבעת השדות באותו צומת-ילד (editKey) עם updateChildren
            java.util.HashMap<String, Object> updates = new java.util.HashMap<>();
            updates.put("name", name);
            updates.put("job", job);
            updates.put("phone", phone);
            updates.put("site", site);
            ref.child(editKey).updateChildren(updates)
                    .addOnSuccessListener(new OnSuccessListener<Void>() {
                        @Override
                        public void onSuccess(Void unused) {
                            // מודיעים למשתמש על הצלחה
                            Toast.makeText(MainActivity.this, "הכרטיס עודכן", Toast.LENGTH_SHORT).show();

                            // סוגרים את מסך העריכה (MainActivity) וחוזרים למסך הקודם
                            finish();
                        }
                    })
                    .addOnFailureListener(new OnFailureListener() {
                        @Override
                        public void onFailure(@NonNull Exception e) {
                            // מודיעים למשתמש במקרה של שגיאה
                            Toast.makeText(MainActivity.this, "העדכון נכשל: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
        }
    }


    private void openCard(Card c) {
        Intent intent = new Intent(this, CardActivity.class);
        intent.putExtra("key", c.getKey());
        intent.putExtra("name", c.getName());
        intent.putExtra("job", c.getJob());
        intent.putExtra("phone", c.getPhone());
        intent.putExtra("site", c.getSite());
        startActivity(intent);
    }

    // שלב 1: יוצרת את ערוץ ההתראות. קוראים לה פעם אחת, בפתיחת האפליקציה
    private void createNotificationChannel() {
        // ערוצים קיימים רק מאנדרואיד 8. במכשיר ישן יותר אין מה ליצור
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // TODO 1: יוצרים את הערוץ ורושמים אותו במערכת
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "כרטיסים חדשים", NotificationManager.IMPORTANCE_DEFAULT);
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(channel);
        }
    }

    // שלב 2: מבקשת מהמשתמש רשות להציג התראות. קוראים לה בפתיחת האפליקציה
    private void askNotificationPermission() {
        // ההרשאה קיימת רק מאנדרואיד 13. במכשיר ישן יותר אין מה לבקש
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // TODO 2: אם עדיין אין הרשאה, מבקשים אותה
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERM_REQUEST);
            }
        }
    }

    // שלב 3: שולחת התראה על כרטיס שנשמר זה עתה בענן
    private void notifyCardSaved(Card c) {
        // לאן מגיעים כשלוחצים על ההתראה: מסך הכרטיס
        Intent intent = new Intent(this, CardActivity.class);
        // TODO 8: מעבירים את חמשת הנתונים של הכרטיס
        intent.putExtra("key", c.getKey());
        intent.putExtra("name", c.getName());
        intent.putExtra("job", c.getJob());
        intent.putExtra("phone", c.getPhone());
        intent.putExtra("site", c.getSite());
        // מסך הכרטיס ייפתח לבדו, בלי מסכים ישנים מתחתיו
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        // TODO 9: עוטפים במעטפה שהמערכת יכולה להפעיל
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(this, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_dialog_email)      // TODO 3: אייקון קטן. חובה!
                        .setContentTitle("הכרטיס נשמר בענן")                    // TODO 4: כותרת ההתראה
                        .setContentText("הכרטיס של " + c.getName())            // TODO 5: שורת התוכן, עם השם שעל הכרטיס
                        .setContentIntent(pi)                                  // TODO 10: מחברים את המעטפה להתראה
                        .setAutoCancel(true);        // ההתראה נעלמת אחרי שלוחצים עליה

        // בלי הרשאה ההתראה לא תוצג, ובלי שום שגיאה. לכן בודקים ומודיעים בעצמנו
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "אין הרשאה להצגת התראות", Toast.LENGTH_LONG).show();
            return;
        }
        // TODO 6: שולחים את ההתראה
        NotificationManagerCompat.from(this).notify(NOTIF_ID, builder.build());
    }

    // מרוקן את ארבעת השדות, כדי שאפשר יהיה להקליד מיד כרטיס חדש
    private void clearForm() {
        etName.setText("");
        etJob.setText("");
        etPhone.setText("");
        etSite.setText("");
        etName.requestFocus();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {

        if (item.getItemId() == R.id.action_add) {
            etName.setText("rtyu");
            etJob.setText("fhkk");
            etPhone.setText("1234567890");
            etSite.setText("sdff");
            return true;
        }

        if (item.getItemId() == R.id.action_reset) {
            etName.setText("");
            etJob.setText("");
            etPhone.setText("");
            etSite.setText("");
            return true;
        }

        if (item.getItemId() == R.id.action_about) {
            Toast.makeText(this, "זוהי דוגמה לתפריט", Toast.LENGTH_SHORT).show();
            return true;
        }

        if (item.getItemId() == R.id.action_list) {
            startActivity(new Intent(this, CardsListActivity.class));
            return true;
        }

        // מחקנו מכאן את הבלוק של action_edit שהיה שייך ל-CardActivity

        return super.onOptionsItemSelected(item);
    }
}