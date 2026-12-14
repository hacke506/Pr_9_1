package com.example.sportsmenxamlhttp

import android.app.Application
import android.content.res.Resources
import android.os.SystemClock
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AthleteScreenTest {
    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun filtersSortsAndExportsTheFullAthleteList() {
        awaitEnabled(R.id.btnDeveloper)
        activityRule.scenario.onActivity { screen ->
            val list = screen.findViewById<RecyclerView>(R.id.rvAthletes)
            val filter = screen.findViewById<EditText>(R.id.etMinGoals)
            val stats = screen.findViewById<TextView>(R.id.tvStats)
            val result = screen.findViewById<TextView>(R.id.tvFilterResult)
            val name = screen.findViewById<EditText>(R.id.etNewName)
            val goals = screen.findViewById<EditText>(R.id.etNewGoals)
            val add = screen.findViewById<Button>(R.id.btnAdd)

            assertEquals(4, list.adapter?.itemCount)
            assertTrue(rowText(list, 3).contains("Без команды"))
            assertTrue(stats.text.contains("21 — Назаров Сергей"))

            filter.setText("9")
            screen.findViewById<Button>(R.id.btnFilter).performClick()
            assertTrue(result.text.contains("2 из 4"))
            assertEquals("Фёдоров Игорь", rowText(list, 0).substringBefore(" |"))
            assertEquals("Назаров Сергей", rowText(list, 1).substringBefore(" |"))

            screen.findViewById<Button>(R.id.btnSort).performClick()
            assertEquals("Назаров Сергей", rowText(list, 0).substringBefore(" |"))
            assertEquals("Фёдоров Игорь", rowText(list, 1).substringBefore(" |"))

            add.performClick()
            assertNotNull(name.error)
            assertNotNull(goals.error)

            name.setText("Сидоров Иван")
            goals.setText("30")
            add.performClick()

            assertEquals(3, list.adapter?.itemCount)
            assertTrue(stats.text.contains("30 — Сидоров Иван"))
            val output = screen.findViewById<TextView>(R.id.tvJsonOutput).text.toString()
            val exported = JsonParser.decodeAthletes(output)
            assertEquals(5, exported.size)
            assertEquals("Сидоров Иван", exported.last().name)
            assertNull(exported.last().team)
            assertTrue(output.contains("\"total\": 5"))
        }
    }

    @Test
    fun findsAthletesByName() {
        awaitEnabled(R.id.btnDeveloper)
        activityRule.scenario.onActivity { screen ->
            val list = screen.findViewById<RecyclerView>(R.id.rvAthletes)
            val search = screen.findViewById<EditText>(R.id.etSearchAthletes)

            search.setText("игорь ФЕДОРОВ")
            assertEquals(1, list.adapter?.itemCount)
            assertTrue(rowText(list, 0).startsWith("Фёдоров Игорь"))

            search.setText("нет такого спортсмена")
            assertEquals(0, list.adapter?.itemCount)

            search.text.clear()
            assertEquals(4, list.adapter?.itemCount)
        }
    }

    @Test
    fun keepsTheListAndDraftWhenSavingInvalidJson() {
        awaitEnabled(R.id.btnDeveloper)
        activityRule.scenario.onActivity { screen ->
            screen.findViewById<Button>(R.id.btnDeveloper).performClick()
            val editor = screen.findViewById<EditText>(R.id.etJsonEditor)
            assertTrue(editor.isShown)
            assertEquals(4, JsonParser.decodeAthletes(editor.text.toString()).size)
            editor.setText("{broken")
            screen.findViewById<Button>(R.id.btnSave).performClick()
        }
        awaitEnabled(R.id.btnSave)
        activityRule.scenario.onActivity { screen ->
            assertEquals("{broken", screen.findViewById<EditText>(R.id.etJsonEditor).text.toString())
            assertEquals(4, screen.findViewById<RecyclerView>(R.id.rvAthletes).adapter?.itemCount)
            assertEquals(
                screen.getString(R.string.athlete_invalid_json),
                screen.findViewById<TextView>(R.id.tvSaveStatus).text.toString()
            )
        }
    }

    @Test
    fun savesEditedJsonAndLoadsItAgain() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "athlete-test-${UUID.randomUUID()}")
        check(directory.mkdir())
        val isolatedApplication = object : Application() {
            override fun getFilesDir(): File = directory
            override fun getResources(): Resources = context.resources
        }
        try {
            lateinit var editorModel: AthleteDataViewModel
            activityRule.scenario.onActivity {
                editorModel = AthleteDataViewModel(isolatedApplication)
            }
            await("Initial JSON did not load") { !editorModel.data.loading }
            activityRule.scenario.onActivity {
                editorModel.openEditor()
                editorModel.updateDraft(
                    """{"athletes":[{"id":7,"name":"Иван Петров","goals":12,"number":5}],"total":100}"""
                )
                editorModel.save()
            }
            await("Edited JSON was not saved") { !editorModel.data.saving }

            lateinit var reloaded: AthleteDataViewModel
            activityRule.scenario.onActivity {
                assertEquals(AthleteDataViewModel.SaveResult.SAVED, editorModel.data.saveResult)
                reloaded = AthleteDataViewModel(isolatedApplication)
            }
            await("Saved JSON did not reload") { !reloaded.data.loading }
            activityRule.scenario.onActivity {
                assertEquals("Иван Петров", reloaded.data.athletes.single().name)
                assertTrue(checkNotNull(reloaded.data.jsonOutput).contains("\"total\": 1"))
                assertTrue(checkNotNull(reloaded.data.jsonOutput).contains("\"number\": 5"))
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun awaitEnabled(viewId: Int) {
        await("Button did not become enabled") { it.findViewById<Button>(viewId).isEnabled }
    }

    private fun await(message: String, condition: (MainActivity) -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 5_000
        do {
            var done = false
            activityRule.scenario.onActivity { done = condition(it) }
            if (done) return
            SystemClock.sleep(25)
        } while (SystemClock.elapsedRealtime() < deadline)
        error(message)
    }

    private fun rowText(list: RecyclerView, position: Int): String {
        val adapter = list.adapter as AthleteAdapter
        val holder = adapter.onCreateViewHolder(list, adapter.getItemViewType(position))
        adapter.onBindViewHolder(holder, position)
        return holder.text.text.toString()
    }
}
