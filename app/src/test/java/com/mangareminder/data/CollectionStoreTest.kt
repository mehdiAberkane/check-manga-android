package com.mangareminder.data

import java.io.File
import java.util.concurrent.Executor
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CollectionStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** Écritures exécutées tout de suite, dans l'ordre : comme le fil d'écriture unique de l'app. */
    private val direct = Executor { it.run() }
    private var saves = 0

    private fun store(clock: () -> Long = { 1_000L }) =
        CollectionStore(SeriesRepository(tmp.root), direct, clock, afterSaved = { saves++ }).also { it.load() }

    private fun reload() = SeriesRepository(tmp.root).load()

    @Test
    fun `modifications enregistrées dans l'ordre et relues à l'identique`() {
        val s = store()
        val id = s.addSeries("Naruto", 72)!!
        s.toggleVolume(id, 1)
        s.toggleVolume(id, 2)
        s.toggleVolume(id, 1)
        s.editSeries(id, "Naruto (édition originale)", 72, SeriesDetails())
        assertEquals(LoadResult.Ok(s.series.value), reload())
        assertEquals(setOf(2), s.series.value.single().ownedVolumes)
        assertEquals(5, saves)
    }

    @Test
    fun `retirer des tomes ignore ceux qui ne sont plus possédés`() {
        val s = store()
        val id = s.addSeries("Naruto", 10)!!
        s.addVolumes(id, setOf(1, 2, 3))
        s.setRead(id, 3, true)
        s.removeVolumes(id, setOf(3, 7))
        assertEquals(setOf(1, 2), s.series.value.single().ownedVolumes)
        assertTrue(s.series.value.single().readVolumes.isEmpty())
        assertEquals(LoadResult.Ok(s.series.value), reload())
    }

    @Test
    fun `ids uniques même dans la même milliseconde`() {
        val s = store(clock = { 42L })
        val a = s.addSeries("A", null)!!
        val b = s.addSeries("B", null)!!
        val c = s.addSeries("C", null)!!
        assertEquals(3, setOf(a, b, c).size)
        assertTrue(b > a && c > b)
    }

    @Test
    fun `liste toujours rangée par titre`() {
        val s = store()
        s.addSeries("Zelda", null)
        s.addSeries("Été indien", null)
        s.addSeries("Akira", null)
        assertEquals(listOf("Akira", "Été indien", "Zelda"), s.series.value.map { it.title })
    }

    @Test
    fun `échec d'écriture signalé`() {
        // Un dossier à la place du fichier temporaire : l'écriture lève une IOException.
        File(tmp.root, "series.json.tmp").mkdir()
        val s = store()
        assertFalse(s.saveFailed.value)
        s.addSeries("Naruto", null)
        assertTrue(s.saveFailed.value)
        assertEquals(0, saves)
        s.dismissSaveError()
        assertFalse(s.saveFailed.value)
    }

    @Test
    fun `tome hors bornes ignoré, retirer un tome efface son prêt`() {
        val s = store()
        val id = s.addSeries("Naruto", null)!!
        s.toggleVolume(id, 0)
        s.toggleVolume(id, 1000)
        s.addVolumes(id, setOf(1, 2, 1000))
        s.lend(id, 2, "Paul", "2026-11-22")
        s.setRead(id, 2, true)
        s.toggleVolume(id, 2)
        val series = s.series.value.single()
        assertEquals(setOf(1), series.ownedVolumes)
        assertEquals(emptyMap<Int, Loan>(), series.loans)
        assertEquals(emptySet<Int>(), series.readVolumes)
    }

    @Test
    fun `suppression puis annulation`() {
        val s = store()
        val id = s.addSeries("Naruto", null)!!
        s.toggleVolume(id, 3)
        val before = s.series.value.single()
        s.deleteSeries(id)
        assertEquals(emptyList<Series>(), s.series.value)
        assertTrue(s.undo())
        assertEquals(listOf(before), s.series.value)
        assertEquals(LoadResult.Ok(listOf(before)), reload())
        assertFalse(s.undo())
    }

    @Test
    fun `import en attente, confirmé puis annulé`() {
        val s = store()
        s.addSeries("Naruto", null)
        val previous = s.series.value
        val imported = listOf(Series(7, "One Piece"), Series(8, "Frieren"))
        s.setPendingImport(imported)
        // Rien n'est appliqué avant la confirmation.
        assertEquals(previous, s.series.value)
        s.confirmImport()
        assertNull(s.pendingImport.value)
        assertEquals(listOf("Frieren", "One Piece"), s.series.value.map { it.title })
        assertEquals(UndoAction.Imported(previous, 2), s.undo.value)
        s.undo()
        assertEquals(previous, s.series.value)
    }

    @Test
    fun `annulation oubliée quand le message disparaît`() {
        val s = store()
        val id = s.addSeries("Naruto", null)!!
        s.deleteSeries(id)
        val action = s.undo.value!!
        s.forgetUndo(UndoAction.Deleted(Series(99, "Autre")))
        assertEquals(action, s.undo.value)
        s.forgetUndo(action)
        assertNull(s.undo.value)
    }

    @Test
    fun `collection illisible, aucune écriture avant le choix de l'utilisateur`() {
        val file = File(tmp.root, "series.json")
        file.writeText("pas du json")
        val s = store()
        assertTrue(s.unreadable.value)
        s.addSeries("Naruto", null)
        assertEquals("pas du json", file.readText())
        assertEquals(emptyList<Series>(), s.series.value)

        // Restauration par import : pas de « Annuler », rien à quoi revenir.
        s.setPendingImport(listOf(Series(1, "One Piece")))
        s.confirmImport()
        assertFalse(s.unreadable.value)
        assertNull(s.undo.value)
        assertEquals(LoadResult.Ok(listOf(Series(1, "One Piece"))), reload())
    }

    @Test
    fun `collection illisible, repartir de zéro`() {
        File(tmp.root, "series.json").writeText("pas du json")
        val s = store()
        s.startEmpty()
        val id = s.addSeries("Naruto", null)!!
        assertNotEquals(0L, id)
        assertEquals(LoadResult.Ok(s.series.value), reload())
    }

    @Test
    fun `surveillance activée puis coupée`() {
        val s = store()
        val id = s.addSeries("Naruto", null)!!
        assertFalse(s.anyWatched)
        assertTrue(s.toggleWatch(id))
        assertTrue(s.anyWatched)
        assertFalse(s.toggleWatch(id))
    }

    @Test
    fun `rien n'est écrit avant la fin du chargement`() {
        SeriesRepository(tmp.root).save(listOf(Series(1, "Naruto")))
        val s = CollectionStore(SeriesRepository(tmp.root), direct, afterSaved = { saves++ })
        assertFalse(s.loaded.value)
        // Une modification avant la lecture écraserait la collection par une liste vide.
        s.addSeries("One Piece", null)
        assertEquals(0, saves)
        assertEquals(LoadResult.Ok(listOf(Series(1, "Naruto"))), reload())

        s.load()
        assertTrue(s.loaded.value)
        assertEquals(listOf("Naruto"), s.series.value.map { it.title })
        // Un second chargement ne relit pas le fichier par-dessus les modifications en mémoire.
        s.addSeries("One Piece", null)
        s.load()
        assertEquals(listOf("Naruto", "One Piece"), s.series.value.map { it.title })
    }

    @Test
    fun `la collection enregistrée est transmise après l'écriture`() {
        var saved: List<Series>? = null
        val s = CollectionStore(SeriesRepository(tmp.root), direct, afterSaved = { saved = it }).also { it.load() }
        s.addSeries("Naruto", null)
        assertEquals(s.series.value, saved)
    }

    @Test
    fun `« Je l'ai » d'une notification, valeurs vérifiées`() {
        val s = store()
        val id = s.addSeries("Naruto", 72)!!
        assertTrue(s.markOwned(id, 12))
        assertEquals(setOf(12), (reload() as LoadResult.Ok).series.single().ownedVolumes)
        // Série inconnue (supprimée depuis la notification), tome hors bornes : rien n'est écrit.
        val before = saves
        assertFalse(s.markOwned(id + 1, 13))
        assertFalse(s.markOwned(id, 0))
        assertFalse(s.markOwned(id, 1000))
        assertEquals(before, saves)
    }

    @Test
    fun `« Je l'ai » refusé tant que la collection n'est pas lue ou est illisible`() {
        assertFalse(CollectionStore(SeriesRepository(tmp.root), direct).markOwned(1, 1))
        File(tmp.root, "series.json").writeText("pas du json")
        assertFalse(store().markOwned(1, 1))
        assertEquals("pas du json", File(tmp.root, "series.json").readText())
    }

    @Test
    fun `ajout refusé au plafond, le fichier reste lisible`() {
        val s = CollectionStore(SeriesRepository(tmp.root), direct, maxSeries = 2, afterSaved = { saves++ })
        s.load()
        s.addSeries("Naruto", null)
        s.addSeries("Bleach", null)
        assertNull(s.addSeries("One Piece", null))
        assertTrue(s.collectionFull.value)
        assertEquals(2, saves)
        assertEquals(2, (reload() as LoadResult.Ok).series.size)
        s.dismissCollectionFull()
        assertFalse(s.collectionFull.value)
    }

    @Test
    fun `titre ou total invalide refusé à l'ajout et à la modification`() {
        val s = store()
        assertNull(s.addSeries("   ", null))
        assertNull(s.addSeries("a".repeat(201), null))
        assertNull(s.addSeries("Naruto", 1000))
        assertEquals(0, saves)
        val id = s.addSeries("  Naruto  ", null)!!
        s.editSeries(id, "", null, SeriesDetails())
        s.editSeries(id, "Naruto", 0, SeriesDetails())
        assertEquals(Series(id, "Naruto"), s.series.value.single())
    }

    @Test
    fun `fichier interne au-dessus du plafond chargé quand même`() {
        val many = (1..SeriesRepository.MAX_SERIES + 1).map { Series(it.toLong(), "S$it") }
        SeriesRepository(tmp.root).save(many)
        val s = store()
        assertFalse(s.unreadable.value)
        assertEquals(SeriesRepository.MAX_SERIES + 1, s.series.value.size)
    }

    @Test
    fun `id énorme déjà présent, pas de débordement`() {
        SeriesRepository(tmp.root).save(listOf(Series(Long.MAX_VALUE, "Naruto")))
        val s = store(clock = { 42L })
        assertEquals(42L, s.addSeries("Bleach", null))
        assertEquals(LoadResult.Ok(s.series.value), reload())
    }

    @Test
    fun `écritures en attente regroupées en une seule, la plus récente`() {
        val queue = mutableListOf<Runnable>()
        val s = CollectionStore(SeriesRepository(tmp.root), { queue += it }, afterSaved = { saves++ })
        s.load()
        val id = s.addSeries("Naruto", null)!!
        s.toggleVolume(id, 1)
        s.toggleVolume(id, 2)
        queue.forEach { it.run() }
        assertEquals(1, saves)
        assertEquals(setOf(1, 2), (reload() as LoadResult.Ok).series.single().ownedVolumes)
    }

    @Test
    fun `collection remplacée par un import, reprise plus tard`() {
        val s = store()
        s.addSeries("Naruto", null)
        val previous = s.series.value
        assertFalse(s.hasBeforeImport.value)
        s.setPendingImport(listOf(Series(7, "One Piece")))
        s.confirmImport()
        assertTrue(s.hasBeforeImport.value)
        assertTrue(store().hasBeforeImport.value)
        assertTrue(s.loadBeforeImport())
        assertEquals(previous, s.pendingImport.value)
    }

    @Test
    fun `deux modifications concurrentes sont toutes deux conservées`() {
        val s = store()
        val id = s.addSeries("Naruto", null)!!
        val threads = listOf(1..200, 201..400).map { volumes ->
            thread { volumes.forEach { s.addVolumes(id, setOf(it)) } }
        }
        threads.forEach { it.join() }
        assertEquals((1..400).toSet(), s.series.value.single().ownedVolumes)
        assertEquals(LoadResult.Ok(s.series.value), reload())
    }

    @Test
    fun `repartir de zéro ou importer laisse toujours le fichier d'origine`() {
        val actions = listOf<(CollectionStore) -> Unit>(
            { it.startEmpty() },
            {
                it.setPendingImport(listOf(Series(1, "One Piece")))
                it.confirmImport()
            },
        )
        actions.forEach { action ->
            tmp.root.listFiles()!!.forEach { it.delete() }
            File(tmp.root, "series.json").writeText("pas du json")
            val s = store()
            // Comme si la copie faite au chargement avait échoué.
            copies().forEach { it.delete() }
            action(s)
            s.addSeries("Naruto", null)
            assertEquals("pas du json", copies().single().readText())
        }
    }

    @Test
    fun `une erreur après l'écriture ne remonte pas`() {
        val s = CollectionStore(SeriesRepository(tmp.root), direct, afterSaved = { error("widget") })
        s.load()
        s.addSeries("Naruto", null)
        assertFalse(s.saveFailed.value)
        assertEquals(LoadResult.Ok(s.series.value), reload())
    }

    private fun copies() = tmp.root.listFiles()!!.filter { it.name.startsWith(SeriesRepository.CORRUPT_PREFIX) }

    @Test
    fun `fusion d'une sauvegarde, annulable`() {
        val s = store()
        s.load()
        s.addSeries("Naruto", null)
        s.setPendingImport(listOf(Series(1, "Bleach")))
        s.mergeImport()
        assertEquals(listOf("Bleach", "Naruto"), s.series.value.map { it.title })
        assertEquals(null, s.pendingImport.value)
        s.undo()
        assertEquals(listOf("Naruto"), s.series.value.map { it.title })
    }

    @Test
    fun `modifier une série borne la note, le commentaire et l'emplacement`() {
        val s = store()
        val id = s.addSeries("Naruto", 72)!!
        s.editSeries(
            id,
            "Naruto",
            72,
            SeriesDetails(rating = 9, comment = "  " + "x".repeat(MAX_COMMENT_LENGTH + 50), location = "   "),
        )
        val bounded = s.series.value.single()
        assertNull(bounded.rating)
        assertEquals(MAX_COMMENT_LENGTH, bounded.comment!!.length)
        assertNull(bounded.location)

        s.editSeries(id, "Naruto", 72, SeriesDetails(rating = 4, comment = " bien ", location = " salon "))
        val edited = s.series.value.single()
        assertEquals(Triple(4, "bien", "salon"), Triple(edited.rating, edited.comment, edited.location))
        assertEquals(LoadResult.Ok(s.series.value), reload())
    }
}
