package app.emojet.keyboard.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.emojet.keyboard.R
import app.emojet.keyboard.custom.CustomEmojiSender
import app.emojet.keyboard.custom.CustomEmojiStore
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** « Mes emojis » : toutes les créations ; en toucher une permet de la modifier, dupliquer, partager, supprimer. */
class MyEmojisActivity : AppCompatActivity() {

    private val store by lazy { CustomEmojiStore(this) }
    private val adapter = Adapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_emojis)
        EdgeToEdgeHelper.setup(this, R.id.toolbar, R.id.content)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val list = findViewById<RecyclerView>(R.id.list)
        list.layoutManager = GridLayoutManager(this, (resources.configuration.screenWidthDp / 96).coerceAtLeast(3))
        list.adapter = adapter
        findViewById<View>(R.id.create).setOnClickListener { startActivity(Intent(this, EmojiEditorActivity::class.java)) }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        adapter.submit(store.ids())
        findViewById<View>(R.id.empty).isVisible = adapter.itemCount == 0
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun openMenu(id: String) {
        val actions = arrayOf(R.string.action_edit, R.string.action_duplicate, R.string.action_share, R.string.action_delete)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.custom_emoji_description)
            .setItems(actions.map(::getString).toTypedArray()) { _, which ->
                when (actions[which]) {
                    R.string.action_edit -> startActivity(EmojiEditorActivity.edit(this, id))
                    R.string.action_duplicate -> { store.duplicate(id); refresh() }
                    R.string.action_share -> CustomEmojiSender(this).shareIntent(id, 1)?.let(::startActivity)
                        ?: Toast.makeText(this, R.string.image_failed, Toast.LENGTH_SHORT).show()
                    R.string.action_delete -> confirmDelete(id)
                }
            }
            .show()
    }

    private fun confirmDelete(id: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_emoji_title)
            .setMessage(R.string.delete_emoji_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> store.delete(id); refresh() }
            .show()
    }

    private inner class Adapter : RecyclerView.Adapter<Adapter.Holder>() {
        private var ids: List<String> = emptyList()

        inner class Holder(val image: ImageView) : RecyclerView.ViewHolder(image)

        @SuppressLint("NotifyDataSetChanged") // une image modifiée garde son identifiant : tout est relu
        fun submit(newIds: List<String>) {
            ids = newIds
            notifyDataSetChanged()
        }

        override fun getItemCount() = ids.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(ImageView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.custom_emoji_description)
        })

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val id = ids[position]
            holder.image.setImageBitmap(store.fullImage(id))
            holder.image.setOnClickListener { openMenu(id) }
        }
    }
}
