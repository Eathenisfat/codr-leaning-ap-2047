package com.codr.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.codr.app.data.Backup
import com.codr.app.data.BackupException
import com.codr.app.data.Progress
import com.codr.app.project.Project
import com.codr.app.project.ProjectStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test fun roundTrip() {
        val progress = Progress(ctx)
        val store = ProjectStore(ctx)
        progress.complete("luau-output", "luau")
        progress.addXp(40)
        progress.saveDraft("play_luau", "print(\"hé\")")
        val p = Project.blank("Obby", "print(1)")
        store.saveNow(p)
        store.dataSet(p.id, "Coins", "1", "25")
        val text = Backup.create(progress, store)

        progress.resetAll()
        store.delete(p.id)
        store.clearData(p.id)
        assertEquals(0, progress.xp)

        assertEquals(1, Backup.restore(text, progress, store))
        assertEquals(40, progress.xp)
        assertTrue(progress.isDone("luau-output"))
        assertEquals(listOf("luau"), progress.recent)
        assertEquals("print(\"hé\")", progress.draft("play_luau"))
        assertEquals("Obby", store.load(p.id)!!.name)
        assertEquals("25", store.dataGet(p.id, "Coins", "1"))
    }

    @Test fun badFileChangesNothing() {
        val progress = Progress(ctx)
        val store = ProjectStore(ctx)
        progress.addXp(10)
        val evil = Backup.create(progress, store).replace("\"places\":[]", "\"places\":[{\"id\":\"../../x\",\"name\":\"x\",\"roots\":[]}]")
        progress.addXp(5)
        for (bad in listOf("hello", "{}", evil)) assertThrows(BackupException::class.java) { Backup.restore(bad, progress, store) }
        assertEquals(15, progress.xp)
    }
}
