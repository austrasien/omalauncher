package dev.omalauncher.apps

import android.content.pm.ApplicationInfo
import dev.omalauncher.apps.AppCategories.Companion.categoryOf
import org.junit.Assert.assertEquals
import org.junit.Test

class AppCategoriesTest {
    private val none = ApplicationInfo.CATEGORY_UNDEFINED

    @Test
    fun openingNumbersOrMailMakesAContactApp() {
        // Even an app that says it's for productivity, as some mail apps do.
        assertEquals(AppCategories.CONTACT, categoryOf("org.example.mail", ApplicationInfo.CATEGORY_PRODUCTIVITY, talks = true))
    }

    @Test
    fun theDeclaredCategoryComesNext() {
        assertEquals(AppCategories.GAMES, categoryOf("org.example.a", ApplicationInfo.CATEGORY_GAME, talks = false))
        assertEquals(AppCategories.WORK, categoryOf("org.example.b", ApplicationInfo.CATEGORY_PRODUCTIVITY, talks = false))
        assertEquals(AppCategories.MEDIA, categoryOf("org.example.c", ApplicationInfo.CATEGORY_VIDEO, talks = false))
        assertEquals(AppCategories.MEDIA, categoryOf("org.example.d", ApplicationInfo.CATEGORY_NEWS, talks = false))
        assertEquals(AppCategories.OUTINGS, categoryOf("org.example.e", ApplicationInfo.CATEGORY_MAPS, talks = false))
        assertEquals(AppCategories.CONTACT, categoryOf("org.example.f", ApplicationInfo.CATEGORY_SOCIAL, talks = false))
    }

    @Test
    fun thenWordsInThePackageNameThenTools() {
        assertEquals(AppCategories.CONTACT, categoryOf("org.example.whatsapp", none, talks = false))
        assertEquals(AppCategories.MEDIA, categoryOf("com.example.spotify.music", none, talks = false))
        assertEquals(AppCategories.OUTINGS, categoryOf("ch.example.sbb", none, talks = false))
        assertEquals(AppCategories.TOOLS, categoryOf("org.example.flashlight", none, talks = false))
    }
}
