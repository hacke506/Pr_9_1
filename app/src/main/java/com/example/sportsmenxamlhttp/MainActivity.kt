package com.example.sportsmenxamlhttp

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.Collator
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private val adapter = AthleteAdapter(emptyList())
    private val nameOrder = Collator.getInstance(Locale.forLanguageTag("ru"))
    private val model: AthleteDataViewModel by viewModels()
    private val editorBack by lazy {
        onBackPressedDispatcher.addCallback(this, enabled = false) {
            if (!model.data.saving) toggleEditor()
        }
    }
    private var minGoals: Int? = null
    private var sortByName = false

    private lateinit var stats: TextView
    private lateinit var filterResult: TextView
    private lateinit var search: EditText
    private lateinit var developerButton: Button
    private lateinit var saveButton: Button
    private lateinit var saveStatus: TextView
    private lateinit var jsonEditor: EditText
    private lateinit var editorPanel: View
    private lateinit var addForm: View
    private lateinit var addButton: Button
    private lateinit var jsonOutput: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val safeArea = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom)
            insets
        }

        stats = findViewById(R.id.tvStats)
        filterResult = findViewById(R.id.tvFilterResult)
        jsonOutput = findViewById(R.id.tvJsonOutput)
        search = findViewById(R.id.etSearchAthletes)
        developerButton = findViewById(R.id.btnDeveloper)
        saveButton = findViewById(R.id.btnSave)
        saveStatus = findViewById(R.id.tvSaveStatus)
        jsonEditor = findViewById(R.id.etJsonEditor)
        editorPanel = findViewById(R.id.jsonEditorPanel)
        addForm = findViewById(R.id.athleteAddForm)
        addButton = findViewById(R.id.btnAdd)
        findViewById<RecyclerView>(R.id.rvAthletes).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }

        minGoals = savedInstanceState?.takeIf { it.containsKey(STATE_MIN_GOALS) }
            ?.getInt(STATE_MIN_GOALS)
        sortByName = savedInstanceState?.getBoolean(STATE_SORTED) ?: false
        search.doAfterTextChanged { renderAthletes() }
        jsonEditor.doAfterTextChanged { model.updateDraft(it.toString()) }
        developerButton.setOnClickListener { toggleEditor() }
        saveButton.setOnClickListener { model.save() }

        val minGoalsInput = findViewById<EditText>(R.id.etMinGoals)
        findViewById<Button>(R.id.btnFilter).setOnClickListener {
            applyFilter(minGoalsInput)
        }
        findViewById<Button>(R.id.btnSort).setOnClickListener {
            sortByName = true
            renderAthletes()
        }

        val nameInput = findViewById<EditText>(R.id.etNewName)
        val goalsInput = findViewById<EditText>(R.id.etNewGoals)
        val teamInput = findViewById<EditText>(R.id.etNewTeam)
        val cityInput = findViewById<EditText>(R.id.etNewCity)
        addButton.setOnClickListener {
            addAthlete(nameInput, goalsInput, teamInput, cityInput)
        }
        model.observableData.observe(this) { renderData() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        minGoals?.let { outState.putInt(STATE_MIN_GOALS, it) }
        outState.putBoolean(STATE_SORTED, sortByName)
    }

    private fun toggleEditor() {
        when {
            model.editorDraft == null -> {
                model.openEditor()
                renderData()
                val scroll = findViewById<NestedScrollView>(R.id.main)
                scroll.post { scroll.smoothScrollTo(0, editorPanel.top) }
            }
            model.hasUnsavedEdits() -> AlertDialog.Builder(this)
                .setMessage(R.string.athlete_discard_prompt)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.athlete_discard) { _, _ -> closeEditor() }
                .show()
            else -> closeEditor()
        }
    }

    private fun closeEditor() {
        model.closeEditor()
        renderData()
    }

    private fun renderData() {
        val data = model.data
        val draft = model.editorDraft
        val editing = draft != null
        editorBack.isEnabled = editing
        editorPanel.isVisible = editing
        addForm.isVisible = !editing
        developerButton.isEnabled = !data.loading && !data.saving
        developerButton.setText(
            if (editing) R.string.athlete_developer_close else R.string.athlete_developer_open
        )
        saveButton.isEnabled = !data.loading && !data.saving && (!data.loadFailed || editing)
        addButton.isEnabled = !data.loading && !data.saving && !data.loadFailed
        jsonEditor.isEnabled = !data.saving
        if (draft != null && jsonEditor.text.toString() != draft) jsonEditor.setText(draft)
        jsonOutput.isVisible = !editing && data.jsonOutput != null
        jsonOutput.text = data.jsonOutput
        val status = when {
            data.saving -> R.string.athlete_saving
            data.saveResult == AthleteDataViewModel.SaveResult.SAVED -> R.string.athlete_saved
            data.saveResult == AthleteDataViewModel.SaveResult.INVALID_JSON -> R.string.athlete_invalid_json
            data.saveResult == AthleteDataViewModel.SaveResult.WRITE_ERROR -> R.string.athlete_save_error
            else -> null
        }
        saveStatus.isVisible = status != null
        if (status != null) saveStatus.setText(status)
        renderAthletes()
    }

    private fun applyFilter(input: EditText) {
        val value = input.text.toString().trim()
        val threshold = value.toIntOrNull()
        if (value.isNotEmpty() && threshold == null) {
            input.error = getString(R.string.athlete_filter_error)
            return
        }

        input.error = null
        minGoals = threshold
        renderAthletes()
    }

    private fun renderAthletes() {
        val data = model.data
        val athletes = data.athletes
        val threshold = minGoals
        val searchTerms = normalizeName(search.text.toString()).trim()
            .split(NAME_SEPARATOR).filter { it.isNotEmpty() }

        val matches = athletes.filter { athlete ->
            val name = normalizeName(athlete.name)
            (threshold == null || athlete.goals > threshold) &&
                searchTerms.all { name.contains(it) }
        }
        val visible = if (sortByName) matches.sortedWith(compareBy(nameOrder) { it.name }) else matches
        adapter.updateList(visible)

        val best = athletes.maxByOrNull { it.goals }
        stats.text = when {
            data.loading -> getString(R.string.athlete_loading)
            data.loadFailed -> getString(R.string.athlete_load_error)
            best == null -> getString(R.string.athlete_stats_empty)
            else -> getString(R.string.athlete_stats, best.goals, best.name)
        }
        filterResult.text = when {
            data.loading || data.loadFailed -> ""
            threshold != null -> getString(R.string.athlete_filter_result, threshold, visible.size, athletes.size)
            searchTerms.isNotEmpty() ->
                getString(R.string.athlete_match_count, visible.size, athletes.size)
            else -> getString(R.string.athlete_filter_all, visible.size)
        }
    }

    private fun normalizeName(name: String): String = name.lowercase(Locale.ROOT).replace('ё', 'е')

    private fun addAthlete(
        nameInput: EditText,
        goalsInput: EditText,
        teamInput: EditText,
        cityInput: EditText
    ) {
        val name = nameInput.text.toString().trim()
        val goals = goalsInput.text.toString().trim().toIntOrNull()
        val teamTitle = teamInput.text.toString().trim()
        val city = cityInput.text.toString().trim()
        nameInput.error = if (name.isBlank()) getString(R.string.athlete_name_error) else null
        goalsInput.error = if (goals == null || goals < 0) {
            getString(R.string.athlete_goals_error)
        } else {
            null
        }
        teamInput.error = if (teamTitle.isEmpty() && city.isNotEmpty()) {
            getString(R.string.athlete_team_error)
        } else {
            null
        }
        if (name.isBlank() || goals == null || goals < 0 || teamInput.error != null) return

        val maxId = model.data.athletes.maxOfOrNull { it.id }?.coerceAtLeast(0) ?: 0
        if (maxId == Int.MAX_VALUE) {
            nameInput.error = getString(R.string.athlete_id_error)
            return
        }
        val team = teamTitle.takeIf { it.isNotEmpty() }?.let { Team(it, city) }
        model.addAthlete(Athlete(id = maxId + 1, name = name, goals = goals, team = team))

        nameInput.text.clear()
        goalsInput.text.clear()
        teamInput.text.clear()
        cityInput.text.clear()
    }

    companion object {
        private val NAME_SEPARATOR = Regex("\\s+")
        private const val STATE_MIN_GOALS = "min_goals"
        private const val STATE_SORTED = "sorted_by_name"
    }
}
