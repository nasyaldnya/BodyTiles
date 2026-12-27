package io.github.nasyaldnya.bodytiles.ui

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.nasyaldnya.bodytiles.BuildConfig
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.data.AppTheme
import io.github.nasyaldnya.bodytiles.data.Mode
import io.github.nasyaldnya.bodytiles.data.SettingsState
import io.github.nasyaldnya.bodytiles.data.SyncError
import io.github.nasyaldnya.bodytiles.data.Units
import io.github.nasyaldnya.bodytiles.design.Templates
import io.github.nasyaldnya.bodytiles.metrics.Formatter
import io.github.nasyaldnya.bodytiles.render.Glyph
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

const val KEY_PAGE = "https://connect.garmin.com/app/settings/personalApiToken"

@Composable
fun Welcome(model: AppModel) {
    var connecting by rememberSaveable { mutableStateOf(false) }
    if (connecting) return ConnectScreen(model, onClose = { connecting = false }, onDone = { })
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // The first thing a new user sees is the product, not a form.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DesignImage(remember { Templates["tide"]!!.design(context) }, Modifier.weight(1f).aspectRatio(1f))
                DesignImage(remember { Templates["contour"]!!.design(context) }, Modifier.weight(1f).aspectRatio(1f))
            }
            DesignImage(remember { Templates["night"]!!.design(context) }, Modifier.fillMaxWidth().aspectRatio(2f))
            Text(stringResource(R.string.wel_title), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.displaySmall)
            Text(stringResource(R.string.wel_text), style = MaterialTheme.typography.bodyLarge, color = LocalInk.current.muted)
        }
        Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(stringResource(R.string.connect), Modifier.fillMaxWidth(), Glyph.KEY) { connecting = true }
            QuietButton(stringResource(R.string.wel_demo), Modifier.fillMaxWidth()) { model.useDemo() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectScreen(model: AppModel, onClose: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val ink = LocalInk.current
    val f = remember(context) { Formatter(context) }
    // Not saveable on purpose: the key must not reach the saved-state bundle.
    var key by remember { mutableStateOf("") }
    var days by rememberSaveable { mutableIntStateOf(365) }
    var created by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var picking by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onDone() }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val today = LocalDate.now()
    val expiry = LocalDate.ofEpochDay(created).plusDays(days.toLong())
    fun submit() {
        checking = true
        error = null
        scope.launch {
            val problem = model.connect(key.trim(), expiry)
            checking = false
            if (problem == null) {
                key = ""
                if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else onDone()
            } else error = when (problem) {
                SyncError.KEY_REJECTED -> R.string.con_bad
                SyncError.OFFLINE -> R.string.con_offline
                SyncError.LIMITED -> R.string.con_limited
                SyncError.SERVER -> R.string.con_server
            }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        TopBar(stringResource(R.string.con_title), onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Text(stringResource(R.string.con_text), style = MaterialTheme.typography.bodyLarge, color = ink.muted)
            Panel {
                PrimaryButton(stringResource(R.string.con_open), Modifier.fillMaxWidth(), Glyph.OPEN) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KEY_PAGE))) }.onFailure { Toast.makeText(context, KEY_PAGE, Toast.LENGTH_LONG).show() }
                }
                listOf(R.string.con_step1, R.string.con_step2, R.string.con_step3, R.string.con_step4, R.string.con_step5).forEachIndexed { i, step ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(ink.raised), contentAlignment = Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.labelLarge) }
                        Text(stringResource(step), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        key, { key = it.filter { c -> c in '!'..'~' }.take(4096); error = null }, Modifier.weight(1f), label = { Text(stringResource(R.string.con_key)) }, singleLine = true, enabled = !checking,
                        isError = error != null, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                    )
                    RoundButton(Glyph.PASTE, stringResource(R.string.con_paste), enabled = !checking) {
                        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
                        clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.let { key = it.filter { c -> c in '!'..'~' }.toString().take(4096); error = null }
                    }
                }
                error?.let { Text(stringResource(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = ink.danger, style = MaterialTheme.typography.bodyMedium) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlyphIcon(Glyph.LOCK, size = 16.dp, tint = ink.muted)
                    Text(stringResource(R.string.con_private), style = MaterialTheme.typography.bodySmall, color = ink.muted)
                }
            }
            Section(stringResource(R.string.con_validity)) {
                Choices(listOf(30 to stringResource(R.string.d30), 90 to stringResource(R.string.d90), 180 to stringResource(R.string.d180), 365 to stringResource(R.string.d365)), days) { days = it }
                val other = created != today.toEpochDay()
                Choices(listOf(false to stringResource(R.string.con_created), true to if (other) f.date(LocalDate.ofEpochDay(created), "d MMMM yyyy") else stringResource(R.string.con_other)), other) { if (it) picking = true else created = today.toEpochDay() }
                Text(stringResource(R.string.con_expires, f.date(expiry, "d MMMM yyyy")), style = MaterialTheme.typography.bodyMedium, color = ink.muted)
            }
        }
        PrimaryButton(stringResource(if (checking) R.string.con_checking else R.string.con_check), Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp, 12.dp), enabled = key.length >= 8 && !checking) { submit() }
    }
    if (picking) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(created).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / 86_400_000 in today.toEpochDay() - 365..today.toEpochDay() },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton({ picker.selectedDateMillis?.let { created = it / 86_400_000 }; picking = false }) { Text(stringResource(R.string.done)) } },
            dismissButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(picker) }
    }
}

@Composable
fun SettingsScreen(model: AppModel, state: SettingsState, nav: Navigator, onLanguage: () -> Unit) {
    val context = LocalContext.current
    val ink = LocalInk.current
    val f = remember(context) { Formatter(context) }
    var asking by remember { mutableStateOf<String?>(null) }
    fun moment(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).let { "${f.day(it.toLocalDate().toString(), LocalDate.now())} ${f.clock(it.toLocalDateTime())}" }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp, 12.dp, 16.dp, 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.tab_settings), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.headlineMedium)
        Panel {
            Text(stringResource(R.string.set_garmin), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(when (state.mode) { Mode.GARMIN -> R.string.set_connected; Mode.DEMO -> R.string.set_demo; Mode.OFF -> R.string.set_off }), style = MaterialTheme.typography.bodyLarge, color = ink.muted)
            if (state.mode == Mode.GARMIN) {
                state.keyExpiryDay?.let { Text(stringResource(R.string.set_expires, f.date(LocalDate.ofEpochDay(it), "d MMMM yyyy")), style = MaterialTheme.typography.bodyMedium, color = ink.muted) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuietButton(stringResource(R.string.set_replace), Modifier.weight(1f), Glyph.KEY) { nav.open(Routes.CONNECT) }
                    QuietButton(stringResource(R.string.set_disconnect), Modifier.weight(1f)) { asking = "disconnect" }
                }
            } else {
                PrimaryButton(stringResource(R.string.connect), Modifier.fillMaxWidth(), Glyph.KEY) { nav.open(Routes.CONNECT) }
                if (state.mode == Mode.OFF) QuietButton(stringResource(R.string.wel_demo), Modifier.fillMaxWidth()) { model.showDemo() }
            }
        }
        if (state.mode == Mode.GARMIN) Panel {
            Text(stringResource(R.string.set_status), style = MaterialTheme.typography.titleMedium)
            FactRow(stringResource(R.string.st_last), if (state.lastSuccess == 0L) stringResource(R.string.st_never) else moment(state.lastSuccess))
            FactRow(stringResource(R.string.st_try), if (state.lastAttempt == 0L) stringResource(R.string.st_never) else moment(state.lastAttempt))
            Text(
                stringResource(when (state.error) { null -> R.string.st_ok; SyncError.OFFLINE -> R.string.err_offline; SyncError.LIMITED -> R.string.err_limited; SyncError.SERVER -> R.string.err_server; SyncError.KEY_REJECTED -> R.string.err_rejected }),
                style = MaterialTheme.typography.bodyMedium, color = if (state.error == null) ink.muted else ink.danger,
            )
        }
        Panel {
            Text(stringResource(R.string.set_look), style = MaterialTheme.typography.titleMedium)
            Materials(state.palette) { id -> model.settings.update { it.copy(palette = id) } }
            Section(stringResource(R.string.set_theme)) {
                Choices(listOf(AppTheme.SYSTEM to stringResource(R.string.th_system), AppTheme.LIGHT to stringResource(R.string.th_light), AppTheme.DARK to stringResource(R.string.th_dark)), state.theme) { t -> model.settings.update { it.copy(theme = t) } }
            }
            Section(stringResource(R.string.set_language)) {
                Choices(listOf(null to stringResource(R.string.la_phone), "ar" to "العربية", "en" to "English", "zh" to "简体中文", "ja" to "日本語"), state.language) { language ->
                    model.settings.update { it.copy(language = language) }
                    model.redrawWidgets()
                    onLanguage()
                }
            }
            Section(stringResource(R.string.set_units)) {
                Choices(listOf(Units.GARMIN to stringResource(R.string.un_garmin), Units.METRIC to stringResource(R.string.un_metric), Units.IMPERIAL to stringResource(R.string.un_imperial)), state.units) { units ->
                    model.settings.update { it.copy(units = units) }
                    model.redrawWidgets()
                }
            }
        }
        Panel {
            Text(stringResource(R.string.set_cycle), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.set_cycle_text), style = MaterialTheme.typography.bodyMedium, color = ink.muted)
            ToggleRow(stringResource(R.string.set_cycle_show), state.cycle) { model.showCycle(it) }
        }
        // Phones offer lock screen widgets from Android 16.
        if (Build.VERSION.SDK_INT >= 36) Panel {
            Text(stringResource(R.string.set_lock), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.set_lock_text), style = MaterialTheme.typography.bodyMedium, color = ink.muted)
        }
        Panel {
            Text(stringResource(R.string.set_battery), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.set_battery_text), style = MaterialTheme.typography.bodyMedium, color = ink.muted)
            QuietButton(stringResource(R.string.set_battery_open), glyph = Glyph.OPEN) {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }
        }
        QuietButton(stringResource(R.string.set_erase), Modifier.fillMaxWidth(), Glyph.DELETE, tint = ink.danger) { asking = "erase" }
        Text(stringResource(R.string.set_about, BuildConfig.VERSION_NAME), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = ink.muted)
    }
    when (asking) {
        "disconnect" -> Confirm(stringResource(R.string.dis_title), stringResource(R.string.dis_text), stringResource(R.string.set_disconnect), true, { asking = null }) { model.disconnect() }
        "erase" -> Confirm(stringResource(R.string.er_title), stringResource(R.string.er_text), stringResource(R.string.er_do), true, { asking = null }) { model.erase(onLanguage) }
    }
}
