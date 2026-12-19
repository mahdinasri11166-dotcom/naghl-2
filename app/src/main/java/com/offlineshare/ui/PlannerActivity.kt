package com.offlineshare.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.planner.LocalStore
import com.offlineshare.planner.PlanEvent
import com.offlineshare.planner.ReminderScheduler
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class PlannerActivity : BaseActivity() {
    private lateinit var list: RecyclerView
    private lateinit var tvDay: MaterialTextView
    private var dayEpoch = startOfDay(System.currentTimeMillis())
    private val fmt = SimpleDateFormat("yyyy/MM/dd (EEE)", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        refresh()
    }

    private fun buildUi(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
            layoutDirection = android.view.View.LAYOUT_DIRECTION_LOCALE
        }
        val toolbar = MaterialToolbar(this).apply {
            title = getString(R.string.planner_title)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationOnClickListener { finish() }
            setNavigationIconTint(0xFFFFFFFF.toInt())
        }
        root.addView(toolbar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val pad = (16 * resources.displayMetrics.density).toInt()
        tvDay = MaterialTextView(this).apply {
            textSize = 16f
            setPadding(pad, pad, pad, pad / 2)
            setTextColor(0xFF0F172A.toInt())
        }
        root.addView(tvDay)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, 0, pad, pad / 2)
        }
        val btnPrev = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "◀"
            setOnClickListener { shiftDay(-1) }
        }
        val btnPick = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.pick_date)
            setOnClickListener { pickDate() }
        }
        val btnNext = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "▶"
            setOnClickListener { shiftDay(1) }
        }
        row.addView(btnPrev, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(btnPick, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f))
        row.addView(btnNext, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(row)

        val btnAdd = MaterialButton(this).apply {
            text = getString(R.string.add_event)
            setOnClickListener { editEvent(null) }
        }
        val lpAdd = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lpAdd.setMargins(pad, 0, pad, pad / 2)
        root.addView(btnAdd, lpAdd)

        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@PlannerActivity)
            setPadding(pad, 0, pad, pad)
        }
        root.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    private fun shiftDay(delta: Int) {
        dayEpoch += delta * 24L * 60 * 60 * 1000
        refresh()
    }

    private fun pickDate() {
        val c = Calendar.getInstance().apply { timeInMillis = dayEpoch }
        DatePickerDialog(this, { _, y, m, d ->
            val cal = Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }
            dayEpoch = cal.timeInMillis
            refresh()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun refresh() {
        tvDay.text = fmt.format(Date(dayEpoch))
        val events = LocalStore.loadEvents(this).filter { it.dayEpoch == dayEpoch }
        list.adapter = object : RecyclerView.Adapter<VH>() {
            override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): VH {
                val tv = MaterialTextView(parent.context).apply {
                    setPadding(24, 28, 24, 28)
                    textSize = 15f
                    setBackgroundColor(0xFFFFFFFF.toInt())
                }
                return VH(tv)
            }
            override fun getItemCount() = events.size
            override fun onBindViewHolder(holder: VH, position: Int) {
                val e = events[position]
                val time = "%02d:%02d".format(e.hour, e.minute)
                val alarm = if (e.remind) " 🔔" else ""
                (holder.itemView as MaterialTextView).text = "$time  ${e.title}$alarm\n${e.note}".trim()
                holder.itemView.setOnClickListener { editEvent(e) }
                holder.itemView.setOnLongClickListener {
                    AlertDialog.Builder(this@PlannerActivity)
                        .setMessage(R.string.delete_confirm)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            if (e.remind) ReminderScheduler.cancel(this@PlannerActivity, e.id.hashCode())
                            LocalStore.deleteEvent(this@PlannerActivity, e.id)
                            refresh()
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                    true
                }
            }
        }
        if (events.isEmpty()) {
            // show empty via single fake? keep empty list
        }
    }

    private class VH(v: android.view.View) : RecyclerView.ViewHolder(v)

    private fun editEvent(existing: PlanEvent?) {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, 0)
        }
        val etTitle = EditText(this).apply {
            hint = getString(R.string.event_title)
            setText(existing?.title.orEmpty())
        }
        val etNote = EditText(this).apply {
            hint = getString(R.string.event_note)
            setText(existing?.note.orEmpty())
            minLines = 2
        }
        var hour = existing?.hour ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        var minute = existing?.minute ?: Calendar.getInstance().get(Calendar.MINUTE)
        val tvTime = MaterialTextView(this).apply {
            text = getString(R.string.event_time) + ": %02d:%02d".format(hour, minute)
            setPadding(0, pad / 2, 0, pad / 2)
            setOnClickListener {
                TimePickerDialog(this@PlannerActivity, { _, h, m ->
                    hour = h; minute = m
                    text = getString(R.string.event_time) + ": %02d:%02d".format(hour, minute)
                }, hour, minute, true).show()
            }
        }
        val sw = SwitchMaterial(this).apply {
            text = getString(R.string.enable_alarm)
            isChecked = existing?.remind == true
        }
        box.addView(etTitle)
        box.addView(etNote)
        box.addView(tvTime)
        box.addView(sw)
        AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.add_event else R.string.edit_event)
            .setView(box)
            .setPositiveButton(R.string.save_settings) { _, _ ->
                val title = etTitle.text.toString().trim()
                if (title.isEmpty()) {
                    Toast.makeText(this, R.string.event_title, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val id = existing?.id ?: LocalStore.newId()
                val e = PlanEvent(id, title, etNote.text.toString().trim(), dayEpoch, hour, minute, sw.isChecked)
                LocalStore.upsertEvent(this, e)
                val trigger = dayEpoch + hour * 3600_000L + minute * 60_000L
                if (e.remind && trigger > System.currentTimeMillis()) {
                    ReminderScheduler.schedule(this, id.hashCode(), trigger, title, e.note)
                    Toast.makeText(this, R.string.alarm_set, Toast.LENGTH_SHORT).show()
                } else {
                    ReminderScheduler.cancel(this, id.hashCode())
                }
                refresh()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    companion object {
        fun startOfDay(ms: Long): Long {
            val c = Calendar.getInstance()
            c.timeInMillis = ms
            c.set(Calendar.HOUR_OF_DAY, 0)
            c.set(Calendar.MINUTE, 0)
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
            return c.timeInMillis
        }
    }
}
