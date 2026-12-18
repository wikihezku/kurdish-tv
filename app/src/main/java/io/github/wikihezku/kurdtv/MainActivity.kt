package io.github.wikihezku.kurdtv

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private lateinit var repo: ChannelRepo
    private lateinit var status: TextView
    private lateinit var grid: RecyclerView
    private val adapter = ChannelAdapter(
        onOpen = { Launcher.open(this, it) },
        onChoose = { Launcher.choose(this, it) },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        repo = ChannelRepo(this)
        status = findViewById(R.id.status)
        grid = findViewById(R.id.grid)

        val widthDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        grid.layoutManager = GridLayoutManager(this, (widthDp / 230).toInt().coerceIn(2, 6))
        grid.adapter = adapter

        findViewById<Button>(R.id.update_button).setOnClickListener { update(manual = true) }
        findViewById<Button>(R.id.address_button).setOnClickListener { editAddress() }

        val local = repo.loadLocal()
        show(local.channels)
        status.text = local.warning ?: getString(R.string.status_count, local.channels.size)
        update(manual = false)
    }

    private fun show(channels: List<Channel>) {
        ChannelStore.channels = channels
        adapter.submit(channels)
        grid.post { grid.getChildAt(0)?.requestFocus() }
    }

    // Fetches the newest list; failures are always shown, never hidden
    private fun update(manual: Boolean) {
        if (repo.listUrl.isBlank()) {
            if (manual) status.text = getString(R.string.no_address)
            return
        }
        status.text = getString(R.string.updating)
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { repo.download() } }
            result.onSuccess {
                show(it)
                status.text = getString(R.string.updated, it.size)
            }.onFailure {
                status.text = getString(R.string.update_failed, it.message ?: it.javaClass.simpleName, adapter.itemCount)
            }
        }
    }

    private fun editAddress() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(repo.listUrl)
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.list_address)
            .setMessage(R.string.list_address_help)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                repo.listUrl = input.text.toString()
                update(manual = true)
            }
            .setNeutralButton(R.string.reset) { _, _ ->
                repo.listUrl = BuildConfig.LIST_URL
                update(manual = true)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}

class ChannelAdapter(
    private val onOpen: (Channel) -> Unit,
    private val onChoose: (Channel) -> Unit,
) : RecyclerView.Adapter<ChannelAdapter.Holder>() {
    private var items: List<Channel> = emptyList()

    fun submit(list: List<Channel>) {
        items = list
        notifyDataSetChanged()
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.name)
        val dialect: TextView = view.findViewById(R.id.dialect)
        val kind: TextView = view.findViewById(R.id.kind)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false)
        view.setOnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.06f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(120).start()
        }
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val channel = items[position]
        holder.name.text = channel.name
        holder.dialect.text = channel.dialect
        holder.kind.text = channel.sources.joinToString(" · ") { it.shortLabel() }
        holder.itemView.setOnClickListener { onOpen(channel) }
        holder.itemView.setOnLongClickListener {
            onChoose(channel)
            true
        }
    }

    override fun getItemCount(): Int = items.size
}
