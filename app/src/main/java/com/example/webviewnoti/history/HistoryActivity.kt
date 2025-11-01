package com.example.webviewnoti.history

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.webviewnoti.R
import com.example.webviewnoti.databinding.ActivityHistoryBinding
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.io.OutputStreamWriter

class HistoryActivity : ComponentActivity() {
    private lateinit var b: ActivityHistoryBinding
    private val dao by lazy { AppDatabase.get(this).historyDao() }

    // Export CSV launcher
    private val createCsv =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
            if (uri != null) lifecycleScope.launch { exportCsvTo(uri) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(b.root)

        // Toolbar
        b.toolbar.title = getString(R.string.menu_history)
        b.toolbar.setNavigationOnClickListener { finish() }
        b.toolbar.inflateMenu(R.menu.history_menu)
        b.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_export -> {
                    createCsv.launch(getString(R.string.export_file_name))
                    true
                }
                else -> false
            }
        }

        // RecyclerView
        val adapter = HistoryListAdapter()
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.adapter = adapter

        // Observe database flow
        dao.page(limit = 200, offset = 0)
            .onEach { adapter.submitList(it) }
            .launchIn(lifecycleScope)

        // Clear button
        b.btnClear.setOnClickListener {
            lifecycleScope.launch { dao.clear() }
        }
    }

    private suspend fun exportCsvTo(uri: Uri) {
        val rows = dao.all()
        contentResolver.openOutputStream(uri)?.use { out ->
            OutputStreamWriter(out, Charsets.UTF_8).use { w ->
                w.appendLine("createdAt,type,title,message,topic,payload")
                for (m in rows.asReversed()) {
                    val ts = m.createdAt
                    val type = m.type.replace(",", " ")
                    val title = m.title.replace("\n", " ").replace(",", " ")
                    val msg = m.message.replace("\n", " ").replace(",", " ")
                    val topic = (m.topic ?: "").replace(",", " ")
                    val payload = (m.payload ?: "").replace("\n", " ").replace(",", " ")
                    w.appendLine("$ts,$type,$title,$msg,$topic,$payload")
                }
                w.flush()
            }
        }
    }
}
