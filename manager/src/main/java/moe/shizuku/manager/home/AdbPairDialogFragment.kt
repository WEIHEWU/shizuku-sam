package moe.shizuku.manager.home

import android.annotation.SuppressLint
import android.app.Application
import android.app.Dialog
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build.VERSION_CODES
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbInvalidPairingCodeException
import moe.shizuku.manager.adb.AdbKey
import moe.shizuku.manager.adb.AdbKeyException
import moe.shizuku.manager.adb.AdbMdns
import moe.shizuku.manager.adb.AdbPairingClient
import moe.shizuku.manager.adb.PreferenceAdbKeyStore
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.maxhz.GlassButtonStyle
import moe.shizuku.manager.maxhz.GlassDialogSurface
import moe.shizuku.manager.maxhz.GlassOutlinedTextField
import moe.shizuku.manager.maxhz.GlassPillButton
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.ui.theme.ShizukuTheme
import moe.shizuku.manager.utils.SettingsHelper
import java.net.ConnectException

@RequiresApi(VERSION_CODES.R)
class AdbPairDialogFragment : DialogFragment() {

    /** Run when the dialog closes, including a successful pairing. */
    var dismissAction: (() -> Unit)? = null

    private val viewModel: ViewModel by activityViewModels()

    private val pairingCodeState = mutableStateOf("")
    private val portState = mutableStateOf("")
    private val pairingCodeErrorState = mutableStateOf<String?>(null)
    private val portErrorState = mutableStateOf<String?>(null)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val hostDialog = ComponentDialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setCanceledOnTouchOutside(false)
            window?.let { win ->
                win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                ShizukuTheme {
                    val isDark = LocalIsDarkTheme.current || LocalAmoledTheme.current
                    val primaryColor = MaterialTheme.colorScheme.primary
                    val ctx = LocalContext.current

                    var pairingCode by remember { pairingCodeState }
                    var port by remember { portState }
                    var pairingCodeError by remember { pairingCodeErrorState }
                    var portError by remember { portErrorState }

                    LaunchedEffect(pairingCode) {
                        if (pairingCodeError != null) pairingCodeError = null
                    }
                    LaunchedEffect(port) {
                        if (portError != null) portError = null
                    }

                    GlassDialogSurface(
                        title = stringResource(R.string.dialog_adb_pairing_title),
                        summary = stringResource(R.string.dialog_adb_pairing_message_manual),
                        window = hostDialog.window,
                        onDismissRequest = { dismissAllowingStateLoss() }
                    ) {
                        GlassPillButton(
                            text = stringResource(R.string.adb_pairing_developer_options),
                            isDark = isDark,
                            style = GlassButtonStyle.Regular,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { SettingsHelper.launchOrHighlightWirelessDebugging(ctx) }
                        )

                        GlassOutlinedTextField(
                            value = pairingCode,
                            onValueChange = { input ->
                                pairingCode = input.filter(Char::isDigit).take(6)
                                pairingCodeError = null
                            },
                            label = { Text(stringResource(R.string.dialog_adb_pairing_paring_code)) },
                            isError = pairingCodeError != null,
                            supportingText = pairingCodeError?.let { err ->
                                { Text(err, fontSize = 11.5.sp) }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isDark = isDark,
                            primaryColor = primaryColor,
                            modifier = Modifier.fillMaxWidth()
                        )

                        GlassOutlinedTextField(
                            value = port,
                            onValueChange = { input ->
                                port = input.filter(Char::isDigit).take(5)
                                portError = null
                            },
                            label = { Text(stringResource(R.string.dialog_adb_port)) },
                            isError = portError != null,
                            supportingText = portError?.let { err ->
                                { Text(err, fontSize = 11.5.sp) }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isDark = isDark,
                            primaryColor = primaryColor,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassPillButton(
                                text = stringResource(android.R.string.cancel),
                                isDark = isDark,
                                style = GlassButtonStyle.Regular,
                                modifier = Modifier.weight(1f),
                                onClick = { dismissAllowingStateLoss() }
                            )
                            GlassPillButton(
                                text = stringResource(android.R.string.ok),
                                isDark = isDark,
                                style = GlassButtonStyle.Prominent(primaryColor),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val portInt = port.toIntOrNull() ?: -1
                                    if (portInt > 65535 || portInt < 1) {
                                        portError = ctx.getString(R.string.dialog_adb_invalid_port)
                                        return@GlassPillButton
                                    }
                                    viewModel.run(portInt, pairingCode)
                                }
                            )
                        }
                    }
                }
            }
        }

        hostDialog.setContentView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        return hostDialog
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        val context = requireContext()
        viewModel.port.observe(this, portObserver)
        viewModel.result.observe(this, resultObserver)
        // Keep context reference valid via requireContext() inside observer
        observedContext = context
    }

    private var observedContext: android.content.Context? = null

    private val portObserver = Observer<Int> { discoveredPort ->
        if (discoveredPort > 0 && portState.value.isEmpty()) {
            portState.value = discoveredPort.toString()
        }
    }

    private val resultObserver = Observer<Throwable?> { error ->
        val ctx = observedContext ?: return@Observer
        if (error == null) {
            dismissAllowingStateLoss()
        } else {
            when (error) {
                is ConnectException -> {
                    portErrorState.value = ctx.getString(R.string.cannot_connect_port)
                }
                is AdbInvalidPairingCodeException -> {
                    pairingCodeErrorState.value = ctx.getString(R.string.paring_code_is_wrong)
                }
                is AdbKeyException -> {
                    Toast.makeText(ctx, ctx.getString(R.string.adb_error_key_store), Toast.LENGTH_LONG)
                        .apply { setGravity(Gravity.CENTER, 0, 0) }.show()
                }
            }
        }
    }

    override fun onStop() {
        viewModel.port.removeObserver(portObserver)
        viewModel.result.removeObserver(resultObserver)
        observedContext = null
        super.onStop()
    }

    fun show(fragmentManager: FragmentManager) {
        if (fragmentManager.isStateSaved) return
        show(fragmentManager, javaClass.simpleName)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        dismissAction?.invoke()
    }
}

@SuppressLint("NewApi")
class ViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = getApplication<Application>().applicationContext

    private val _result = MutableLiveData<Throwable?>()
    val result = _result as LiveData<Throwable?>

    private val _port = MutableLiveData<Int>()
    val port = _port as LiveData<Int>

    @Volatile
    private var resolvedHost: String = "127.0.0.1"

    private val adbMdns: AdbMdns = AdbMdns(appContext, AdbMdns.TLS_PAIRING) {
        if (it.second > 0) resolvedHost = it.first
        _port.postValue(it.second)
    }

    init {
        adbMdns.start()
    }

    fun run(port: Int, password: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val host = resolvedHost

            val key = try {
                AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku")
            } catch (e: Throwable) {
                e.printStackTrace()
                _result.postValue(AdbKeyException(e))
                return@launch
            }

            runCatching {
                AdbPairingClient(host, port, password, key).use { it.start() }
            }.onFailure {
                _result.postValue(it)
                it.printStackTrace()
            }.onSuccess {
                if (!it) return@onSuccess
                ShizukuSettings.setAdbPaired(true)
                ShizukuReceiverStarter.start(
                    appContext,
                    reason = "pairing-dialog",
                    startMethod = ShizukuSettings.StartMethod.WIRELESS,
                    replaceInFlight = true
                )
                _result.postValue(null)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        adbMdns.stop()
    }
}
