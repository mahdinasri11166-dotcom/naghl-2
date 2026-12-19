package com.offlineshare.ui

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.planner.LocalStore
import com.offlineshare.planner.NoteItem

class NotesListActivity : BaseActivity() {
    private lateinit var list: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        val toolbar = MaterialToolbar(this).apply {
            title = getString(R.string.notes_list_title)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        }
        root.addView(toolbar)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val btn = MaterialButton(this).apply {
            text = getString(R.string.add_note)
            setOnClickListener { edit(null) }
        }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(pad, pad, pad, pad / 2)
        root.addView(btn, lp)
        val btnSecure = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.tool_notes)
            setOnClickListener { startActivity(android.content.Intent(this@NotesListActivity, SecureNotesActivity::class.java)) }
        }
        val lp2 = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp2.setMargins(pad, 0, pad, pad / 2)
        root.addView(btnSecure, lp2)
        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@NotesListActivity)
            setPadding(pad, 0, pad, pad)
        }
        root.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        refresh()
    }

    private fun refresh() {
        val notes = LocalStore.loadNotes(this)
        list.adapter = object : RecyclerView.Adapter<VH>() {
            override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): VH {
                val tv = MaterialTextView(parent.context).apply {
                    setPadding(28, 28, 28, 28)
                    textSize = 15f
                    setBackgroundColor(0xFFFFFFFF.toInt())
                }
                return VH(tv)
            }
            override fun getItemCount() = notes.size
            override fun onBindViewHolder(holder: VH, position: Int) {
                val n = notes[position]
                (holder.itemView as MaterialTextView).text = "${n.title}\n${n.body.take(120)}"
                holder.itemView.setOnClickListener { edit(n) }
                holder.itemView.setOnLongClickListener {
                    AlertDialog.Builder(this@NotesListActivity)
                        .setMessage(R.string.delete_confirm)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            LocalStore.deleteNote(this@NotesListActivity, n.id)
                            refresh()
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                    true
                }
            }
        }
    }

    private class VH(v: android.view.View) : RecyclerView.ViewHolder(v)

    private fun edit(existing: NoteItem?) {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, 0) }
        val etTitle = EditText(this).apply { hint = getString(R.string.note_title); setText(existing?.title.orEmpty()) }
        val etBody = EditText(this).apply {
            hint = getString(R.string.note_body)
            setText(existing?.body.orEmpty())
            minLines = 5
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
        }
        box.addView(etTitle)
        box.addView(etBody)
        AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.add_note else R.string.edit_note)
            .setView(box)
            .setPositiveButton(R.string.save_settings) { _, _ ->
                val title = etTitle.text.toString().trim().ifEmpty { getString(R.string.notes_list_title) }
                val note = NoteItem(
                    existing?.id ?: LocalStore.newId(),
                    title,
                    etBody.text.toString(),
                    System.currentTimeMillis()
                )
                LocalStore.upsertNote(this, note)
                refresh()
                Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
