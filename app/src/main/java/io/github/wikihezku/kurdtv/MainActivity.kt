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
    private lateinit var appUpdateButton: Button
    private var appUpdate: AppUpdate? = null
    private var downloading = false
    private var mainStatus: CharSequence = ""
    private var appNote: String? = null
    private var allChannels: List<Channel> = emptyList()
    private lateinit var filterButtons: Map<String, Button>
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
        findViewById<Button>(R.id.language_button).setOnClickListener { chooseLanguage() }
        appUpdateButton = findViewById(R.id.app_update_button)
        filterButtons = mapOf(
            FILTER_ALL to findViewById(R.id.filter_all),
            FILTER_KURMANCI to findViewById(R.id.filter_kurmanci),
            FILTER_SORANI to findViewById(R.id.filter_sorani),
        )
        filterButtons.forEach { (key, button) -> button.setOnClickListener { setFilter(key) } }
        appUpdateButton.setOnClickListener { appUpdate?.let { askToUpdate(it) } }

        val local = repo.loadLocal()
        show(local.channels)
        setStatus(local.warning ?: getString(R.string.status_count, local.channels.size))
        update(manual = false)
        checkAppUpdate()
    }

    // Shows a status line; a failed app update check stays visible under it
    private fun setStatus(text: CharSequence) {
        mainStatus = text
        status.text = appNote?.let { "$text\n$it" } ?: text
    }

    private fun show(channels: List<Channel>) {
        allChannels = channels
        ChannelStore.channels = channels
        applyFilter(focusGrid = true)
    }

    private val filter: String
        get() = getSharedPreferences("settings", MODE_PRIVATE).getString("filter", FILTER_ALL) ?: FILTER_ALL

    private fun setFilter(key: String) {
        getSharedPreferences("settings", MODE_PRIVATE).edit().putString("filter", key).apply()
        applyFilter(focusGrid = false)
    }

    // Shows all channels, or only those whose dialects include Kurmancî or Soranî
    private fun applyFilter(focusGrid: Boolean) {
        val key = filter
        val shown = when (key) {
            FILTER_KURMANCI -> allChannels.filter { it.speaks("Kurmanc") }
            FILTER_SORANI -> allChannels.filter { it.speaks("Soran") }
            else -> allChannels
        }
        ChannelStore.visible = shown
        adapter.submit(shown)
        filterButtons.forEach { (k, button) ->
            button.isSelected = k == key
            button.alpha = if (k == key) 1f else 0.55f
        }
        if (focusGrid) grid.post { grid.getChildAt(0)?.requestFocus() }
    }

    // Fetches the newest list; failures are always shown, never hidden
    private fun update(manual: Boolean) {
        if (repo.listUrl.isBlank()) {
            if (manual) setStatus(getString(R.string.no_address))
            return
        }
        setStatus(getString(R.string.updating))
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { repo.download() } }
            result.onSuccess {
                show(it)
                setStatus(getString(R.string.updated, it.size))
            }.onFailure {
                setStatus(getString(R.string.update_failed, it.describe(this@MainActivity), allChannels.size))
            }
        }
    }

    // Looks for a newer app file on GitHub and shows the Update button when there is one
    private fun checkAppUpdate() {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { Updater.check() } }
            result.onSuccess { found ->
                appUpdate = found
                appUpdateButton.visibility = if (found == null) View.GONE else View.VISIBLE
                if (found != null) appUpdateButton.text = getString(R.string.app_update, found.versionName)
            }.onFailure {
                appNote = getString(R.string.app_check_failed, it.describe(this@MainActivity))
                setStatus(mainStatus)
            }
        }
    }

    private fun askToUpdate(update: AppUpdate) {
        if (downloading) return
        if (!Updater.canInstall(this)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.app_allow_title)
                .setMessage(R.string.app_allow_message)
                .setPositiveButton(R.string.app_allow_yes) { _, _ -> Updater.openInstallSetting(this) }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.app_update_title, update.versionName))
            .setMessage(getString(R.string.app_update_message, update.versionName, BuildConfig.VERSION_NAME))
            .setPositiveButton(R.string.app_update_yes) { _, _ -> downloadUpdate(update) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun downloadUpdate(update: AppUpdate) {
        downloading = true
        appUpdateButton.isEnabled = false
        setStatus(getString(R.string.app_downloading, update.versionName, 0))
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Updater.download(this@MainActivity, update) { percent ->
                        runOnUiThread { setStatus(getString(R.string.app_downloading, update.versionName, percent)) }
                    }
                }
            }
            downloading = false
            appUpdateButton.isEnabled = true
            result.onSuccess { file ->
                setStatus(getString(R.string.status_count, allChannels.size))
                Updater.install(this@MainActivity, file)
            }.onFailure {
                setStatus(getString(R.string.app_download_failed, it.describe(this@MainActivity)))
            }
        }
    }

    // Kurmancî, English, or the device's language; the screen redraws in the new language
    private fun chooseLanguage() {
        val tags = arrayOf(Lang.KURMANCI, Lang.ENGLISH, "")
        val names = arrayOf<CharSequence>("Kurmancî", "English", getString(R.string.language_device))
        val current = tags.indexOf(Lang.chosen()).coerceAtLeast(2)
        AlertDialog.Builder(this)
            .setTitle(R.string.language)
            .setSingleChoiceItems(names, current) { dialog, which ->
                dialog.dismiss()
                if (which != current) Lang.choose(tags[which])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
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

private const val FILTER_ALL = "all"
private const val FILTER_KURMANCI = "kurmanci"
private const val FILTER_SORANI = "sorani"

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
        holder.dialect.text = channel.dialect(holder.itemView.context)
        holder.kind.text = channel.sources.joinToString(" · ") { it.shortLabel(holder.itemView.context) }
        holder.itemView.setOnClickListener { onOpen(channel) }
        holder.itemView.setOnLongClickListener {
            onChoose(channel)
            true
        }
    }

    override fun getItemCount(): Int = items.size
}
