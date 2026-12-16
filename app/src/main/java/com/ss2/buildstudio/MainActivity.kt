package com.ss2.buildstudio

import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private val Gold = Color(0xFFE7B957)
private val Bg = Color(0xFF0D0F12)
private val Panel = Color(0xFF191C22)
private val Panel2 = Color(0xFF22262E)
private val Muted = Color(0xFFA3A8B3)
private val Good = Color(0xFF66C99A)
private val Danger = Color(0xFFFF7777)

private data class StudioProject(
    val workspace: File,
    val root: File,
    val name: String,
    val sourceName: String,
    val fileCount: Int,
    val extractedBytes: Long,
    val modules: List<String>,
    val hasSettings: Boolean,
    val hasWrapper: Boolean
)

private enum class StudioScreen { HOME, EDITOR }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudioApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var projects by remember { mutableStateOf(loadProjects(context)) }
    var current by remember { mutableStateOf<StudioProject?>(null) }
    var screen by remember { mutableStateOf(StudioScreen.HOME) }
    var step by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("برای شروع یک پروژه ZIP وارد کن.") }
    var errorMessage by remember { mutableStateOf("") }

    var appName by remember { mutableStateOf("") }
    var packageName by remember { mutableStateOf("") }
    var apkName by remember { mutableStateOf("") }
    var versionName by remember { mutableStateOf("1.0") }
    var versionCode by remember { mutableStateOf("1") }
    var selectedModule by remember { mutableStateOf("app") }
    var stagedIconPath by remember { mutableStateOf("") }
    var applied by remember { mutableStateOf(false) }
    var diagnosisInput by remember { mutableStateOf("") }
    var diagnosis by remember { mutableStateOf("") }

    fun openProject(project: StudioProject) {
        current = project
        appName = project.name
        packageName = readCurrentApplicationId(project) ?: makePackageId(project.name)
        apkName = safeFileName(project.name) + ".apk"
        versionName = readCurrentVersionName(project) ?: "1.0"
        versionCode = readCurrentVersionCode(project) ?: "1"
        selectedModule = project.modules.firstOrNull() ?: "."
        stagedIconPath = ""
        applied = false
        diagnosisInput = ""
        diagnosis = ""
        status = "پروژه باز شد. تنظیمات را بررسی کن."
        step = 0
        screen = StudioScreen.EDITOR
    }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                errorMessage = ""
                status = "در حال دریافت و بررسی فایل ZIP…"
                try {
                    val imported = withContext(Dispatchers.IO) { importProject(context, uri) }
                    projects = loadProjects(context)
                    openProject(imported)
                } catch (e: Exception) {
                    errorMessage = friendlyError(e.message)
                    status = "وارد کردن پروژه انجام نشد."
                } finally {
                    busy = false
                }
            }
        }
    }

    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                try {
                    stagedIconPath = withContext(Dispatchers.IO) { stageIcon(context, uri).absolutePath }
                    status = "آیکون انتخاب شد و آماده اعمال است."
                    applied = false
                } catch (e: Exception) {
                    errorMessage = "خواندن تصویر ناموفق بود: ${friendlyError(e.message)}"
                } finally {
                    busy = false
                }
            }
        }
    }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        val project = current
        if (uri != null && project != null) {
            scope.launch {
                busy = true
                status = "در حال ساخت ZIP خروجی…"
                try {
                    withContext(Dispatchers.IO) { exportProject(context, project.root, uri, appName) }
                    status = "ZIP تنظیم‌شده ذخیره شد. حالا می‌توانی آن را با موتور بیلد اجرا کنی."
                } catch (e: Exception) {
                    errorMessage = "ساخت ZIP ناموفق بود: ${friendlyError(e.message)}"
                } finally {
                    busy = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold,
            secondary = Gold,
            background = Bg,
            surface = Panel,
            onPrimary = Color(0xFF171717),
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = Bg,
            topBar = {
                TopAppBar(
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("SS2 BUILD STUDIO", fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                            Text("ANDROID PROJECT WORKSPACE", color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
                        }
                    },
                    navigationIcon = {
                        Box(
                            Modifier.padding(start = 12.dp).size(38.dp)
                                .background(Gold, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text("SS2", color = Color.Black, fontWeight = FontWeight.Black) }
                    },
                    actions = {
                        if (screen == StudioScreen.EDITOR) {
                            IconButton(onClick = { screen = StudioScreen.HOME; current = null }) {
                                Icon(Icons.Default.Home, "خانه", tint = Gold)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg)
                )
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                if (screen == StudioScreen.HOME) {
                    HomeScreen(
                        projects = projects,
                        busy = busy,
                        status = status,
                        error = errorMessage,
                        onImport = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                        onOpen = { openProject(it) },
                        onDelete = { project ->
                            scope.launch {
                                withContext(Dispatchers.IO) { project.workspace.deleteRecursively() }
                                projects = loadProjects(context)
                                status = "پروژه از فضای داخلی برنامه حذف شد."
                            }
                        }
                    )
                } else {
                    EditorScreen(
                        project = current,
                        step = step,
                        appName = appName,
                        onAppName = { appName = it; applied = false },
                        packageName = packageName,
                        onPackage = { packageName = it; applied = false },
                        apkName = apkName,
                        onApkName = { apkName = it; applied = false },
                        versionName = versionName,
                        onVersionName = { versionName = it; applied = false },
                        versionCode = versionCode,
                        onVersionCode = { versionCode = it; applied = false },
                        selectedModule = selectedModule,
                        onModule = { selectedModule = it; applied = false },
                        stagedIconPath = stagedIconPath,
                        applied = applied,
                        busy = busy,
                        status = status,
                        error = errorMessage,
                        diagnosisInput = diagnosisInput,
                        onDiagnosisInput = { diagnosisInput = it; diagnosis = "" },
                        diagnosis = diagnosis,
                        onDiagnose = { diagnosis = diagnoseBuildError(diagnosisInput) },
                        onStep = { step = it },
                        onPickIcon = { iconPicker.launch(arrayOf("image/png", "image/jpeg", "image/webp")) },
                        onApply = {
                            val project = current
                            if (project == null) {
                                errorMessage = "پروژه‌ای انتخاب نشده است."
                            } else if (!validPackage(packageName)) {
                                errorMessage = "شناسه برنامه معتبر نیست. نمونه: com.ss2.myapp"
                            } else if (versionCode.toIntOrNull() == null || (versionCode.toIntOrNull() ?: 0) < 1) {
                                errorMessage = "شماره نسخه باید عددی بزرگ‌تر از صفر باشد."
                            } else if (appName.isBlank()) {
                                errorMessage = "نام برنامه خالی است."
                            } else {
                                scope.launch {
                                    busy = true
                                    errorMessage = ""
                                    status = "در حال اعمال تنظیمات روی فایل‌های واقعی پروژه…"
                                    try {
                                        withContext(Dispatchers.IO) {
                                            applyCustomization(
                                                project = project,
                                                modulePath = selectedModule,
                                                appName = appName.trim(),
                                                applicationId = packageName.trim(),
                                                versionName = versionName.trim().ifBlank { "1.0" },
                                                versionCode = versionCode.toInt(),
                                                apkName = apkName.trim().ifBlank { safeFileName(appName) + ".apk" },
                                                iconPath = stagedIconPath
                                            )
                                        }
                                        applied = true
                                        status = "تنظیمات در فایل‌های پروژه اعمال شد."
                                    } catch (e: Exception) {
                                        errorMessage = friendlyError(e.message)
                                        status = "اعمال تنظیمات ناموفق بود."
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        },
                        onExport = {
                            val suggested = safeFileName(appName.ifBlank { current?.name ?: "SS2Project" }) + "-configured.zip"
                            exportPicker.launch(suggested)
                        },
                        onHome = { screen = StudioScreen.HOME; current = null }
                    )
                }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "SS2 • BUILT FOR ANDROID PROJECTS",
                    color = Muted,
                    fontSize = 9.sp,
                    letterSpacing = 1.3.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    projects: List<StudioProject>,
    busy: Boolean,
    status: String,
    error: String,
    onImport: () -> Unit,
    onOpen: (StudioProject) -> Unit,
    onDelete: (StudioProject) -> Unit
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("فضای کار پروژه", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
            Text("پروژه اندرویدی را وارد کن، تنظیماتش را تغییر بده و ZIP آماده بیلد بگیر.", color = Muted, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("پروژه‌ها", projects.size.toString(), Modifier.weight(1f))
            StatCard("وضعیت", if (busy) "در حال کار" else "آماده", Modifier.weight(1f))
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel2),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF49402D))
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.size(58.dp).background(Color(0xFF39301D), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.FolderZip, null, tint = Gold, modifier = Modifier.size(31.dp))
                }
                Text("افزودن پروژه جدید", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("فایل ZIP پروژه Android Studio یا Gradle را انتخاب کن.", color = Muted, fontSize = 11.sp)
                Button(
                    onClick = onImport,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("انتخاب فایل ZIP", fontWeight = FontWeight.Bold)
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
                Text(status, color = Muted, fontSize = 11.sp)
                if (error.isNotBlank()) Text(error, color = Danger, fontSize = 11.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("پروژه‌های اخیر", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.weight(1f))
            Text("${projects.size} مورد", color = Muted, fontSize = 10.sp)
        }
        if (projects.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Inventory2, null, tint = Muted, modifier = Modifier.size(36.dp))
                    Text("هنوز پروژه‌ای وارد نشده است.", color = Muted, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(projects, key = { it.workspace.absolutePath }) { project ->
                    ProjectCard(project, onClick = { onOpen(project) }, onDelete = { onDelete(project) })
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Panel, RoundedCornerShape(14.dp)).border(1.dp, Color(0xFF2C3039), RoundedCornerShape(14.dp)).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = Muted, fontSize = 10.sp)
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Gold)
    }
}

@Composable
private fun ProjectCard(project: StudioProject, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(15.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF30343D))
    ) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(Color(0xFF3B321F), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Android, null, tint = Gold, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(project.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(project.sourceName, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${project.fileCount} فایل  •  ${formatBytes(project.extractedBytes)}", color = Muted, fontSize = 9.sp)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, "حذف پروژه", tint = Muted) }
            Icon(Icons.Default.ChevronRight, null, tint = Gold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(
    project: StudioProject?, step: Int,
    appName: String, onAppName: (String) -> Unit,
    packageName: String, onPackage: (String) -> Unit,
    apkName: String, onApkName: (String) -> Unit,
    versionName: String, onVersionName: (String) -> Unit,
    versionCode: String, onVersionCode: (String) -> Unit,
    selectedModule: String, onModule: (String) -> Unit,
    stagedIconPath: String, applied: Boolean, busy: Boolean,
    status: String, error: String,
    diagnosisInput: String, onDiagnosisInput: (String) -> Unit,
    diagnosis: String, onDiagnose: () -> Unit,
    onStep: (Int) -> Unit, onPickIcon: () -> Unit,
    onApply: () -> Unit, onExport: () -> Unit, onHome: () -> Unit
) {
    val moduleMenu = remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(project?.name ?: "پروژه", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(project?.sourceName ?: "", color = Muted, fontSize = 10.sp)
            }
            OutlinedButton(onClick = onHome, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) {
                Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("پروژه‌ها", fontSize = 10.sp)
            }
        }
        StepBar(step)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (step) {
                0 -> SectionCard("۱. مشخصات پروژه", "ساختار ZIP بررسی شده و فایل‌های اصلی شناسایی شده‌اند.") {
                    InfoTile("نام فایل ورودی", project?.sourceName ?: "—")
                    InfoTile("حجم استخراج‌شده", project?.let { formatBytes(it.extractedBytes) } ?: "—")
                    InfoTile("تعداد فایل‌ها", project?.fileCount?.toString() ?: "—")
                    InfoTile("مسیر ریشه Gradle", project?.root?.absolutePath ?: "—")
                    InfoTile("تنظیمات Gradle", if (project?.hasSettings == true) "پیدا شد" else "پیدا نشد")
                    InfoTile("Gradle Wrapper", if (project?.hasWrapper == true) "موجود است" else "موجود نیست")
                    InfoTile("ماژول‌های اندروید", project?.modules?.joinToString().orEmpty().ifBlank { "تشخیص داده نشد" })
                    Text("اگر ZIP فقط سورس خام یا فایل APK باشد، به‌عنوان پروژه Gradle قابل بیلد نیست.", color = Muted, fontSize = 11.sp)
                    NavigationButtons(onBack = onHome, onNext = { onStep(1) }, onSkip = { onStep(1) }, backLabel = "خانه")
                }
                1 -> SectionCard("۲. نام و خروجی", "نام برنامه در فایل Manifest و نام APK در خروجی استفاده می‌شود.") {
                    StudioField("نام نمایشی برنامه", appName, onAppName, "My App")
                    StudioField("نام فایل APK", apkName, onApkName, "MyApp.apk")
                    Text("نام APK فقط نام خروجی است؛ نام برنامه داخل خود پروژه با فیلد بالا تغییر می‌کند.", color = Muted, fontSize = 10.sp)
                    NavigationButtons(onBack = { onStep(0) }, onNext = { if (apkName.isBlank()) onApkName(safeFileName(appName) + ".apk"); onStep(2) }, onSkip = { onStep(2) })
                }
                2 -> SectionCard("۳. شناسه و ماژول", "شناسه برنامه به‌صورت واقعی در فایل Gradle ماژول انتخابی اعمال می‌شود.") {
                    StudioField("شناسه برنامه", packageName, onPackage, "com.ss2.myapp")
                    Text("نمونه: com.ss2.myapp  •  فقط حروف انگلیسی، عدد و نقطه", color = Muted, fontSize = 10.sp)
                    Text("ماژول هدف", color = Muted, fontSize = 11.sp)
                    Box {
                        OutlinedButton(onClick = { moduleMenu.value = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedModule, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ExpandMore, null)
                        }
                        DropdownMenu(expanded = moduleMenu.value, onDismissRequest = { moduleMenu.value = false }) {
                            (project?.modules ?: listOf(".")).forEach { module ->
                                DropdownMenuItem(text = { Text(module) }, onClick = { onModule(module); moduleMenu.value = false })
                            }
                        }
                    }
                    Text("اگر پروژه چندماژولی است، ماژولی را انتخاب کن که برنامه اصلی و AndroidManifest.xml داخل آن است.", color = Muted, fontSize = 10.sp)
                    NavigationButtons(onBack = { onStep(1) }, onNext = { onStep(3) }, onSkip = { onPackage(makePackageId(appName)); onStep(3) })
                }
                3 -> SectionCard("۴. نسخه و آیکون", "نسخه برنامه و تصویر آیکون در سورس پروژه اعمال می‌شوند.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { StudioField("نسخه", versionName, onVersionName, "1.0") }
                        Box(Modifier.weight(1f)) { StudioField("کد نسخه", versionCode, onVersionCode, "1") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(66.dp).background(Panel2, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                            if (stagedIconPath.isNotBlank()) {
                                val bitmap = remember(stagedIconPath) { BitmapFactory.decodeFile(stagedIconPath) }
                                if (bitmap != null) androidx.compose.foundation.Image(bitmap.asImageBitmap(), null, modifier = Modifier.fillMaxSize().padding(5.dp))
                                else Icon(Icons.Default.Image, null, tint = Gold)
                            } else Icon(Icons.Default.AddPhotoAlternate, null, tint = Gold, modifier = Modifier.size(28.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (stagedIconPath.isBlank()) "آیکون سفارشی انتخاب نشده" else "آیکون انتخاب شد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("تصویر مربعی PNG یا JPG پیشنهاد می‌شود.", color = Muted, fontSize = 10.sp)
                            TextButton(onClick = onPickIcon, contentPadding = PaddingValues(0.dp)) { Text("انتخاب تصویر", color = Gold) }
                        }
                    }
                    NavigationButtons(onBack = { onStep(2) }, onNext = { onStep(4) }, onSkip = { onVersionName("1.0"); onVersionCode("1"); onStep(4) })
                }
                else -> SectionCard("۵. اعمال و خروجی", "تنظیمات را روی فایل‌های واقعی پروژه بنویس و سپس ZIP آماده بیلد بساز.") {
                    InfoTile("نام برنامه", appName)
                    InfoTile("شناسه برنامه", packageName)
                    InfoTile("ماژول", selectedModule)
                    InfoTile("نسخه", "$versionName ($versionCode)")
                    InfoTile("فایل خروجی", apkName)
                    InfoTile("آیکون", if (stagedIconPath.isBlank()) "آیکون پیش‌فرض حفظ می‌شود" else "آیکون سفارشی آماده است")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(if (applied) Icons.Default.CheckCircle else Icons.Default.Info, null, tint = if (applied) Good else Gold)
                        Text(if (applied) "تغییرات روی سورس پروژه اعمال شده‌اند." else "هنوز تغییرات روی سورس نوشته نشده‌اند.", fontSize = 11.sp)
                    }
                    Button(onClick = onApply, enabled = !busy, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black)) {
                        Icon(Icons.Default.Tune, null)
                        Spacer(Modifier.width(6.dp))
                        Text("اعمال تنظیمات روی پروژه", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = onExport, enabled = !busy && applied, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Archive, null)
                        Spacer(Modifier.width(6.dp))
                        Text("ساخت ZIP آماده بیلد")
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
                    Text(status, color = Muted, fontSize = 10.sp)
                    if (error.isNotBlank()) Text(error, color = Danger, fontSize = 11.sp)
                    Divider(color = Color(0xFF343842))
                    Text("تشخیص خطای Gradle", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    OutlinedTextField(
                        value = diagnosisInput,
                        onValueChange = onDiagnosisInput,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
                        placeholder = { Text("متن خطای بیلد را اینجا جای‌گذاری کن…", color = Muted) },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold, unfocusedBorderColor = Color(0xFF3B404A), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedButton(onClick = onDiagnose, enabled = diagnosisInput.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("توضیح خطا به فارسی") }
                    if (diagnosis.isNotBlank()) Text(diagnosis, color = Color(0xFFE7D7B3), fontSize = 11.sp)
                    NavigationButtons(onBack = { onStep(3) }, onNext = onHome, nextLabel = "پایان", showSkip = false)
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
    }
}

@Composable
private fun StepBar(step: Int) {
    val labels = listOf("پروژه", "نام", "شناسه", "آیکون", "خروجی")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        labels.forEachIndexed { index, label ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxWidth().height(5.dp).background(if (index <= step) Gold else Color(0xFF343842), RoundedCornerShape(9.dp)))
                Text(label, color = if (index == step) Gold else Muted, fontSize = 9.sp, fontWeight = if (index == step) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(20.dp)).border(1.dp, Color(0xFF2C3039), RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 11.sp)
        content()
    }
}

@Composable
private fun InfoTile(label: String, value: String) {
    Column(Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(11.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = Muted, fontSize = 9.sp)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StudioField(label: String, value: String, onValue: (String) -> Unit, hint: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Muted, fontSize = 10.sp)
        OutlinedTextField(
            value = value, onValueChange = onValue, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(hint, color = Muted) }, singleLine = true, shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold, unfocusedBorderColor = Color(0xFF3B404A), focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Gold)
        )
    }
}

@Composable
private fun NavigationButtons(
    onBack: () -> Unit, onNext: () -> Unit, onSkip: (() -> Unit)? = null,
    backLabel: String = "قبلی", nextLabel: String = "ادامه", showSkip: Boolean = true
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text(backLabel) }
        Button(onClick = onNext, modifier = Modifier.weight(1.2f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black)) {
            Text(nextLabel, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Default.ArrowForward, null, modifier = Modifier.size(16.dp))
        }
    }
    if (showSkip && onSkip != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onSkip) {
                Text("رد کردن این مرحله", color = Muted)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.SkipNext, null, tint = Muted)
            }
        }
    }
}

private fun importProject(context: Context, uri: Uri): StudioProject {
    val sourceName = queryDisplayName(context, uri).ifBlank { "android-project.zip" }
    require(sourceName.endsWith(".zip", true)) { "فایل انتخابی ZIP نیست." }
    val workspace = File(context.filesDir, "projects/project_${System.currentTimeMillis()}")
    require(workspace.mkdirs() || workspace.isDirectory) { "ساخت پوشه پروژه ناموفق بود." }
    var count = 0
    var entriesSeen = 0
    var totalBytes = 0L
    val maxBytes = 700L * 1024L * 1024L
    val rootCanonical = workspace.canonicalPath

    try {
        val input = context.contentResolver.openInputStream(uri) ?: error("فایل انتخاب‌شده قابل خواندن نیست.")
        input.use { raw ->
            ZipInputStream(raw).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    entriesSeen++
                    require(entriesSeen <= 50000) { "تعداد ورودی‌های ZIP بیش از حد مجاز است." }
                    val entryName = entry.name.replace('\\', '/')
                    require(!entryName.startsWith("/") && !entryName.split('/').contains("..")) { "ZIP شامل مسیر فایل ناامن است." }
                    val output = File(workspace, entryName).canonicalFile
                    require(output.path.startsWith(rootCanonical + File.separator) || output.path == rootCanonical) { "ZIP شامل مسیر فایل ناامن است." }
                    if (entry.isDirectory) {
                        output.mkdirs()
                    } else {
                        output.parentFile?.mkdirs()
                        FileOutputStream(output).use { out ->
                            val buffer = ByteArray(16384)
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                if (read == 0) continue
                                totalBytes += read
                                require(totalBytes <= maxBytes) { "حجم استخراج از ۷۰۰ مگابایت بیشتر شد." }
                                out.write(buffer, 0, read)
                            }
                        }
                        count++
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        val projectName = sourceName.removeSuffix(".zip").removeSuffix(".ZIP").ifBlank { "Android Project" }
        saveProjectMeta(workspace, projectName, sourceName, count, totalBytes)
        return buildProjectInfo(workspace)
    } catch (e: Exception) {
        workspace.deleteRecursively()
        throw e
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    var cursor: Cursor? = null
    return try {
        cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        if (cursor != null && cursor.moveToFirst()) cursor.getString(0) ?: "project.zip" else uri.lastPathSegment?.substringAfterLast('/') ?: "project.zip"
    } catch (_: Exception) {
        uri.lastPathSegment?.substringAfterLast('/') ?: "project.zip"
    } finally { cursor?.close() }
}

private fun saveProjectMeta(workspace: File, name: String, source: String, count: Int, bytes: Long) {
    val properties = Properties().apply {
        setProperty("name", name)
        setProperty("source", source)
        setProperty("files", count.toString())
        setProperty("bytes", bytes.toString())
    }
    File(workspace, ".ss2-project.properties").outputStream().use { properties.store(it, "SS2 Build Studio project") }
}

private fun loadProjects(context: Context): List<StudioProject> {
    val base = File(context.filesDir, "projects")
    if (!base.exists()) return emptyList()
    return base.listFiles()?.filter { File(it, ".ss2-project.properties").isFile }?.mapNotNull {
        try { buildProjectInfo(it) } catch (_: Exception) { null }
    }?.sortedByDescending { it.workspace.lastModified() } ?: emptyList()
}

private fun buildProjectInfo(workspace: File): StudioProject {
    val properties = Properties()
    File(workspace, ".ss2-project.properties").inputStream().use { properties.load(it) }
    val gradleRoot = findGradleRoot(workspace) ?: workspace
    val modules = findAndroidModules(gradleRoot).ifEmpty { listOf(".") }
    return StudioProject(
        workspace = workspace,
        root = gradleRoot,
        name = properties.getProperty("name", workspace.name),
        sourceName = properties.getProperty("source", "project.zip"),
        fileCount = properties.getProperty("files", "0").toIntOrNull() ?: 0,
        extractedBytes = properties.getProperty("bytes", "0").toLongOrNull() ?: 0L,
        modules = modules,
        hasSettings = File(gradleRoot, "settings.gradle").exists() || File(gradleRoot, "settings.gradle.kts").exists(),
        hasWrapper = File(gradleRoot, "gradlew").exists() || File(gradleRoot, "gradlew.bat").exists()
    )
}

private fun findGradleRoot(workspace: File): File? {
    if (hasGradleSettings(workspace)) return workspace
    return workspace.walkTopDown().maxDepth(5).firstOrNull { it.isDirectory && hasGradleSettings(it) }
}

private fun hasGradleSettings(dir: File): Boolean = File(dir, "settings.gradle").isFile || File(dir, "settings.gradle.kts").isFile

private fun findAndroidModules(root: File): List<String> {
    val found = root.walkTopDown().maxDepth(5)
        .onEnter { dir -> dir == root || (!dir.name.startsWith(".") && dir.name !in setOf("build", ".gradle", "node_modules")) }
        .filter { dir ->
            dir.isDirectory &&
                (File(dir, "build.gradle").isFile || File(dir, "build.gradle.kts").isFile) &&
                File(dir, "src/main/AndroidManifest.xml").isFile
        }
        .map { dir -> root.toURI().relativize(dir.toURI()).path.trimEnd('/').ifBlank { "." } }
        .toList()
    return found.distinct().sorted()
}

private fun selectedModuleDir(project: StudioProject, modulePath: String): File = if (modulePath == ".") project.root else File(project.root, modulePath)

private fun applyCustomization(
    project: StudioProject,
    modulePath: String,
    appName: String,
    applicationId: String,
    versionName: String,
    versionCode: Int,
    apkName: String,
    iconPath: String
) {
    val module = selectedModuleDir(project, modulePath)
    val gradle = sequenceOf(File(module, "build.gradle.kts"), File(module, "build.gradle")).firstOrNull { it.isFile }
        ?: error("فایل build.gradle یا build.gradle.kts در ماژول انتخابی پیدا نشد.")
    val manifest = File(module, "src/main/AndroidManifest.xml")
    require(manifest.isFile) { "AndroidManifest.xml در ماژول انتخابی پیدا نشد." }

    val isKts = gradle.name.endsWith(".kts")
    val patchedGradle = patchGradle(gradle.readText(), applicationId, versionName, versionCode, isKts)
    val patchedManifest = patchManifest(manifest.readText(), appName, iconPath.isNotBlank())
    gradle.writeText(patchedGradle)
    manifest.writeText(patchedManifest)

    if (iconPath.isNotBlank()) {
        val iconDir = File(module, "src/main/res/drawable-nodpi").apply { mkdirs() }
        val iconOut = File(iconDir, "ss2_launcher_icon.png")
        val bitmap = BitmapFactory.decodeFile(iconPath) ?: error("تصویر آیکون قابل خواندن نیست.")
        val maxSide = 512
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
        FileOutputStream(iconOut).use { out ->
            require(scaled.compress(Bitmap.CompressFormat.PNG, 100, out)) { "ذخیره آیکون ناموفق بود." }
        }
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
    }

    val meta = Properties().apply {
        setProperty("appName", appName)
        setProperty("applicationId", applicationId)
        setProperty("versionName", versionName)
        setProperty("versionCode", versionCode.toString())
        setProperty("module", modulePath)
        setProperty("apkName", if (apkName.endsWith(".apk", true)) apkName else "$apkName.apk")
        setProperty("updatedAt", System.currentTimeMillis().toString())
    }
    File(project.root, ".ss2-build-studio.properties").outputStream().use { meta.store(it, "SS2 Build Studio configuration") }
}

private fun patchGradle(source: String, appId: String, versionName: String, versionCode: Int, isKts: Boolean): String {
    var text = source
    val idRegex = Regex("""(?m)applicationId\s*(?:=\s*)?[\"'][^\"']+[\"']""")
    val codeRegex = Regex("""(?m)versionCode\s*(?:=\s*)?\d+""")
    val nameRegex = Regex("""(?m)versionName\s*(?:=\s*)?[\"'][^\"']*[\"']""")

    if (idRegex.containsMatchIn(text)) {
        text = idRegex.replace(text) { if (isKts) "applicationId = \"$appId\"" else "applicationId \"$appId\"" }
    }
    if (codeRegex.containsMatchIn(text)) {
        text = codeRegex.replace(text) { if (isKts) "versionCode = $versionCode" else "versionCode $versionCode" }
    }
    if (nameRegex.containsMatchIn(text)) {
        text = nameRegex.replace(text) { if (isKts) "versionName = \"$versionName\"" else "versionName \"$versionName\"" }
    }

    val missing = buildList {
        if (!idRegex.containsMatchIn(source)) add(if (isKts) "applicationId = \"$appId\"" else "applicationId \"$appId\"")
        if (!codeRegex.containsMatchIn(source)) add(if (isKts) "versionCode = $versionCode" else "versionCode $versionCode")
        if (!nameRegex.containsMatchIn(source)) add(if (isKts) "versionName = \"$versionName\"" else "versionName \"$versionName\"")
    }
    if (missing.isNotEmpty()) {
        val defaultConfig = Regex("""(?m)defaultConfig\s*\{""").find(text)
            ?: error("بخش defaultConfig در فایل Gradle پیدا نشد؛ ساختار این پروژه نیاز به تنظیم دستی دارد.")
        val insertion = defaultConfig.value + "\n        " + missing.joinToString("\n        ")
        text = text.replaceRange(defaultConfig.range, insertion)
    }
    return text
}

private fun patchManifest(source: String, appName: String, hasIcon: Boolean): String {
    val appTag = Regex("""<application\b[^>]*>""", RegexOption.IGNORE_CASE).find(source)
        ?: error("تگ application در AndroidManifest.xml پیدا نشد.")
    var tag = appTag.value
    tag = replaceOrAddAndroidAttribute(tag, "label", xmlEscape(appName))
    if (hasIcon) {
        tag = replaceOrAddAndroidAttribute(tag, "icon", "@drawable/ss2_launcher_icon")
        tag = replaceOrAddAndroidAttribute(tag, "roundIcon", "@drawable/ss2_launcher_icon")
    }
    return source.replaceRange(appTag.range, tag)
}

private fun replaceOrAddAndroidAttribute(tag: String, name: String, value: String): String {
    val attribute = Regex("""android:$name\s*=\s*\"[^\"]*\"|android:$name\s*=\s*'[^']*'""")
    val replacement = "android:$name=\"$value\""
    return if (attribute.containsMatchIn(tag)) attribute.replace(tag, replacement) else tag.replaceFirst(Regex("<application\\b"), "<application $replacement")
}

private fun stageIcon(context: Context, uri: Uri): File {
    val bitmap = context.contentResolver.openInputStream(uri).use { input ->
        requireNotNull(input) { "فایل تصویر خوانده نشد." }
        BitmapFactory.decodeStream(input)
    } ?: error("فرمت تصویر پشتیبانی نمی‌شود.")
    val maxSide = 1024
    val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
    val dir = File(context.filesDir, "staged-icons").apply { mkdirs() }
    val outFile = File(dir, "icon_${System.currentTimeMillis()}.png")
    FileOutputStream(outFile).use { out -> require(scaled.compress(Bitmap.CompressFormat.PNG, 100, out)) { "تبدیل تصویر به PNG ناموفق بود." } }
    if (scaled !== bitmap) scaled.recycle()
    bitmap.recycle()
    return outFile
}

private fun exportProject(context: Context, root: File, destination: Uri, appName: String) {
    val output = context.contentResolver.openOutputStream(destination) ?: error("فایل خروجی قابل نوشتن نیست.")
    output.use { raw ->
        ZipOutputStream(raw).use { zip ->
            val rootPath = root.canonicalPath
            val excluded = setOf(".git", ".gradle", "build", ".idea", "node_modules")
            root.walkTopDown().forEach { file ->
                if (file == root) return@forEach
                val relative = file.canonicalPath.removePrefix(rootPath).trimStart(File.separatorChar)
                val segments = relative.split(File.separatorChar)
                if (segments.any { it in excluded } || relative == "local.properties" || relative == ".ss2-project.properties") return@forEach
                if (file.isFile) {
                    zip.putNextEntry(ZipEntry(relative.replace(File.separatorChar, '/')))
                    file.inputStream().use { input -> input.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }
}

private fun readCurrentApplicationId(project: StudioProject): String? {
    val meta = File(project.root, ".ss2-build-studio.properties")
    if (meta.isFile) Properties().apply { meta.inputStream().use { load(it) } }.getProperty("applicationId")?.let { return it }
    val module = project.modules.firstOrNull()?.let { selectedModuleDir(project, it) } ?: project.root
    val file = sequenceOf(File(module, "build.gradle.kts"), File(module, "build.gradle")).firstOrNull { it.isFile } ?: return null
    return Regex("""applicationId\s*(?:=\s*)?[\"']([^\"']+)[\"']""").find(file.readText())?.groupValues?.getOrNull(1)
}

private fun readCurrentVersionName(project: StudioProject): String? {
    val meta = File(project.root, ".ss2-build-studio.properties")
    if (meta.isFile) Properties().apply { meta.inputStream().use { load(it) } }.getProperty("versionName")?.let { return it }
    val module = project.modules.firstOrNull()?.let { selectedModuleDir(project, it) } ?: project.root
    val file = sequenceOf(File(module, "build.gradle.kts"), File(module, "build.gradle")).firstOrNull { it.isFile } ?: return null
    return Regex("""versionName\s*(?:=\s*)?[\"']([^\"']*)[\"']""").find(file.readText())?.groupValues?.getOrNull(1)
}

private fun readCurrentVersionCode(project: StudioProject): String? {
    val meta = File(project.root, ".ss2-build-studio.properties")
    if (meta.isFile) Properties().apply { meta.inputStream().use { load(it) } }.getProperty("versionCode")?.let { return it }
    val module = project.modules.firstOrNull()?.let { selectedModuleDir(project, it) } ?: project.root
    val file = sequenceOf(File(module, "build.gradle.kts"), File(module, "build.gradle")).firstOrNull { it.isFile } ?: return null
    return Regex("""versionCode\s*(?:=\s*)?(\d+)""").find(file.readText())?.groupValues?.getOrNull(1)
}

private fun safeFileName(value: String): String = value.trim().replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-', '.').ifBlank { "MyApp" }

private fun makePackageId(value: String): String {
    val parts = value.lowercase(Locale.US).split(Regex("[^a-z0-9]+" )).filter { it.isNotBlank() }
    return "com.ss2." + parts.joinToString(".").ifBlank { "myapp" }.take(45).trim('.')
}

private fun validPackage(value: String): Boolean = value.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))

private fun xmlEscape(value: String): String = value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun friendlyError(message: String?): String = when {
    message.isNullOrBlank() -> "دلیل خطا مشخص نشد."
    message.contains("space", true) -> "فضای ذخیره‌سازی کافی نیست."
    message.contains("permission", true) -> "دسترسی لازم به فایل داده نشده است."
    message.contains("unsafe", true) -> "ZIP شامل مسیر فایل ناامن است و استخراج متوقف شد."
    else -> message
}

private fun diagnoseBuildError(log: String): String {
    val text = log.lowercase(Locale.US)
    return when {
        "sdk location not found" in text || "local.properties" in text -> "مسیر Android SDK پیدا نشده است. SDK باید نصب باشد و ANDROID_HOME یا local.properties به مسیر درست اشاره کند."
        "failed to find target" in text || "platforms;android-" in text -> "نسخه Android SDK موردنیاز پروژه نصب نیست. مقدار compileSdk را پیدا کن و همان پلتفرم را نصب کن."
        "minimum supported gradle version" in text || "requires at least gradle" in text -> "نسخه Gradle با Android Gradle Plugin سازگار نیست. نسخه Wrapper پروژه باید با پلاگین هماهنگ شود."
        "duplicate class" in text -> "یک کلاس از دو وابستگی مختلف وارد پروژه شده است. وابستگی‌های تکراری را بررسی کن."
        "manifest merger failed" in text -> "تنظیمات AndroidManifest.xml بین برنامه و کتابخانه‌ها ناسازگارند. جزئیات Manifest Merger را بررسی کن."
        "could not resolve" in text || "could not find" in text -> "یک کتابخانه یا پلاگین دریافت نشده است. اینترنت و مخزن‌های google() و mavenCentral() را بررسی کن."
        "unresolved reference" in text -> "کد به یک کلاس، تابع یا کتابخانه ناشناخته اشاره می‌کند. importها و وابستگی‌ها را بررسی کن."
        "out of memory" in text || "java heap space" in text -> "حافظه کافی در اختیار Gradle نیست. مقدار حافظه Gradle و برنامه‌های باز را بررسی کن."
        "uses-sdk:minsdkversion" in text -> "حداقل نسخه اندروید یک کتابخانه از minSdk پروژه بالاتر است؛ نسخه کتابخانه یا minSdk باید سازگار شود."
        "keystore" in text || "signingconfig" in text -> "تنظیمات امضای APK کامل یا معتبر نیست. مسیر و اطلاعات keystore را بررسی کن."
        "build failed" in text || "failure:" in text -> "بیلد شکست خورده، اما برای تشخیص دقیق باید چند خط قبل از اولین پیام خطا هم بررسی شود."
        else -> "الگوی شناخته‌شده‌ای پیدا نشد. اولین خط خطا و بخش What went wrong را هم وارد کن."
    }
}
