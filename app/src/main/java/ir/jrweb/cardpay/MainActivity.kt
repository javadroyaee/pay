package ir.jrweb.cardpay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

val PurpleNavy = Color(0xFF2D1B4E)
val BrandOrange = Color(0xFFF97316)
val SoftBg = Color(0xFFF8FAFC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                JRwebCardPayApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JRwebCardPayApp() {
    val context = LocalContext.current
    val prefs = remember { PrefsManager(context) }
    var selectedTab by remember { mutableIntStateOf(0) }

    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasSmsPermission = perms[Manifest.permission.RECEIVE_SMS] == true
    }

    LaunchedEffect(Unit) {
        if (!hasSmsPermission) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("کارت به کارت هوشمند JRweb", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleNavy)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("گزارش پیامک‌ها") },
                    icon = { Text("📩", fontSize = 18.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("تنظیمات اتصال") },
                    icon = { Text("⚙️", fontSize = 18.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    label = { Text("راهنمای نصب") },
                    icon = { Text("📘", fontSize = 18.sp) }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize().background(SoftBg)) {
            when (selectedTab) {
                0 -> LogsScreen(prefs, hasSmsPermission) {
                    permissionLauncher.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
                }
                1 -> SettingsScreen(prefs)
                2 -> GuideScreen()
            }
        }
    }
}

@Composable
fun LogsScreen(prefs: PrefsManager, hasPermission: Boolean, onRequestPerm: () -> Unit) {
    var logs by remember { mutableStateOf(prefs.getLogs()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        if (!hasPermission) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEDD5)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("مجوز خواندن پیامک صادر نشده است!", fontWeight = FontWeight.Bold, color = Color(0xFF9A3412))
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onRequestPerm,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandOrange)
                    ) {
                        Text("اعطای مجوز پیامک", color = Color.White)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("آخرین پیامک‌های پردازش‌شده", fontWeight = FontWeight.Bold, color = PurpleNavy, fontSize = 16.sp)
            TextButton(onClick = { logs = prefs.getLogs() }) {
                Text("بروزرسانی", color = BrandOrange, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(logs) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("فرستنده: ${item.optString("sender")}", fontWeight = FontWeight.Bold, color = PurpleNavy)
                            Text(item.optString("time"), color = Color.Gray, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("مبلغ: ${item.optLong("amount")} ریال", color = BrandOrange, fontWeight = FontWeight.Bold)
                        Text("وضعیت: ${item.optString("status")}", fontSize = 13.sp, color = Color.DarkGray)
                        Text(item.optString("snippet"), fontSize = 12.sp, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(prefs: PrefsManager) {
    val context = LocalContext.current
    var siteUrl by remember { mutableStateOf(prefs.siteUrl) }
    var secretKey by remember { mutableStateOf(prefs.secretKey) }
    var allowedSenders by remember { mutableStateOf(prefs.allowedSenders) }
    var depositKeywords by remember { mutableStateOf(prefs.depositKeywords) }
    var smsIsToman by remember { mutableStateOf(prefs.smsIsToman) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("تنظیمات اتصال به سایت", fontWeight = FontWeight.Bold, color = PurpleNavy, fontSize = 17.sp)

        OutlinedTextField(
            value = siteUrl,
            onValueChange = { siteUrl = it },
            label = { Text("آدرس سایت (مثلاً jrweb.ir)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = secretKey,
            onValueChange = { secretKey = it },
            label = { Text("کلید امنیتی افزونه (Secret Key)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = allowedSenders,
            onValueChange = { allowedSenders = it },
            label = { Text("سرشماره‌های مجاز بانک (با ویرگول جدا کنید)") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = depositKeywords,
            onValueChange = { depositKeywords = it },
            label = { Text("کلمات کلیدی واریز (با ویرگول جدا کنید)") },
            modifier = Modifier.fillMaxWidth()
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = smsIsToman, onCheckedChange = { smsIsToman = it })
            Text("بانک من پیامک را به تومان می‌فرستد (در حالت عادی خاموش باشد)")
        }

        Button(
            onClick = {
                prefs.siteUrl = siteUrl
                siteUrl = prefs.siteUrl
                prefs.secretKey = secretKey
                prefs.allowedSenders = allowedSenders
                prefs.depositKeywords = depositKeywords
                prefs.smsIsToman = smsIsToman
                Toast.makeText(context, "تنظیمات با موفقیت ذخیره شد", Toast.LENGTH_SHORT).show()
            },
            colors = ButtonDefaults.buttonColors(containerColor = BrandOrange),
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("ذخیره تنظیمات", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "پشتیبانی: تماس با ما (jrweb.ir/business)",
            color = PurpleNavy,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://jrweb.ir/business")))
            }
        )
    }
}

@Composable
fun GuideScreen() {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("راهنمای راه‌اندازی سریع اپلیکیشن", fontWeight = FontWeight.Bold, color = PurpleNavy, fontSize = 18.sp)
        Text("۱. ابتدا افزونه کارت به کارت JRweb را روی وردپرس نصب و فعال کنید.")
        Text("۲. در پیشخوان وردپرس، وارد منوی «کارت به کارت JRweb» شوید و کلید امنیتی (Secret Key) را کپی کنید.")
        Text("۳. در تب «تنظیمات اتصال» همین برنامه، آدرس سایت خود را وارد کنید (برنامه به صورت خودکار آدرس را استانداردسازی می‌کند).")
        Text("۴. سرشماره‌های پیامکی بانک خود (مثلاً 09999987641 یا +982000 یا نام بانک) را وارد کنید تا پیامک‌های متفرقه بررسی نشوند.")
        Text("۵. کلمات کلیدی واریز (مانند واریز، نشست، افزایش) را تنظیم کنید. هر کلمه جدیدی را می‌توانید با ویرگول اضافه نمایید.")
        Text("۶. در تنظیمات باتری گوشی، برنامه JRweb Card Pay را در حالت بدون محدودیت (Unrestricted) قرار دهید تا در پس‌زمینه بسته نشود.")
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://jrweb.ir/business")))
            },
            colors = ButtonDefaults.buttonColors(containerColor = PurpleNavy),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("تماس با ما (پشتیبانی JRweb)", color = Color.White)
        }
    }
}
