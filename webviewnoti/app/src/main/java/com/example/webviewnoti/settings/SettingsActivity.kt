package com.example.webviewnoti.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.webviewnoti.databinding.ActivitySettingsBinding
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    private lateinit var b: ActivitySettingsBinding
    private val repo by lazy { SettingsRepo(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)

        // Toolbar back
        b.toolbar.setNavigationOnClickListener { finish() }

        // observe settings
        repo.flow.onEach { cfg ->
            b.edtVolt.setText(cfg.voltageTh.toString())
            b.edtCurr.setText(cfg.currentTh.toString())
            b.chkEnableVolt.isChecked = cfg.enableVoltage
            b.chkEnableCurr.isChecked = cfg.enableCurrent
            b.chkNotifyPartial.isChecked = cfg.notifyPartialRestore
            b.chkNotifyFull.isChecked = cfg.notifyFullRestore
        }.launchIn(lifecycleScope)

        // save
        b.btnSave.setOnClickListener {
            val v = b.edtVolt.text.toString().toDoubleOrNull() ?: 250.0
            val a = b.edtCurr.text.toString().toDoubleOrNull() ?: 10.0
            val cfg = AlarmConfig(
                voltageTh = v,
                currentTh = a,
                enableVoltage = b.chkEnableVolt.isChecked,
                enableCurrent = b.chkEnableCurr.isChecked,
                notifyPartialRestore = b.chkNotifyPartial.isChecked,
                notifyFullRestore = b.chkNotifyFull.isChecked
            )
            lifecycleScope.launch {
                repo.save(cfg)
                finish()
            }
        }
    }
}
