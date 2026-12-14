package com.example.sportsmenxamlhttp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AthleteAdapter(private var items: List<Athlete>) :
    RecyclerView.Adapter<AthleteAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(android.R.id.text1)
    }

    fun updateList(newList: List<Athlete>) {
        items = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(android.R.layout.simple_list_item_1, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val context = holder.text.context
        val teamTitle = item.team?.title ?: context.getString(R.string.athlete_no_team)
        holder.text.text = context.getString(
            R.string.athlete_row, item.name, item.goals, teamTitle, item.positions.size
        )
    }

    override fun getItemCount() = items.size
}
