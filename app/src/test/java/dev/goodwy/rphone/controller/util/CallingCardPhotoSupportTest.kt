package dev.goodwy.rphone.controller.util

import android.app.Activity
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallingCardPhotoSupportTest {

    @Test
    fun googlePhotosSpecsPreferStandardPhotosThenPhotosGoWithPickThenGetContent() {
        val actual = CallingCardPhotoSupport.googlePhotosPickerSpecs()
        val expected = listOf(
            CallingCardPhotoSupport.GooglePhotosPickerSpec(
                packageName = "com.google.android.apps.photos",
                action = Intent.ACTION_PICK,
                category = null
            ),
            CallingCardPhotoSupport.GooglePhotosPickerSpec(
                packageName = "com.google.android.apps.photos",
                action = Intent.ACTION_GET_CONTENT,
                category = Intent.CATEGORY_OPENABLE
            ),
            CallingCardPhotoSupport.GooglePhotosPickerSpec(
                packageName = "com.google.android.apps.photosgo",
                action = Intent.ACTION_PICK,
                category = null
            ),
            CallingCardPhotoSupport.GooglePhotosPickerSpec(
                packageName = "com.google.android.apps.photosgo",
                action = Intent.ACTION_GET_CONTENT,
                category = Intent.CATEGORY_OPENABLE
            )
        )
        assertEquals(expected, actual)
    }

    @Test
    fun filterResolvableSpecsFallsBackToPhotosGoWhenStandardPhotosIsMissing() {
        val resolvable = CallingCardPhotoSupport.filterResolvableGooglePhotosSpecs { spec ->
            spec.packageName == "com.google.android.apps.photosgo" &&
                spec.action == Intent.ACTION_GET_CONTENT
        }

        assertEquals(1, resolvable.size)
        assertEquals("com.google.android.apps.photosgo", resolvable.first().packageName)
        assertEquals(Intent.ACTION_GET_CONTENT, resolvable.first().action)
        assertEquals(Intent.CATEGORY_OPENABLE, resolvable.first().category)
    }

    @Test
    fun filterResolvableSpecsReturnsEmptyWhenNeitherAppCanHandlePicker() {
        val resolvable = CallingCardPhotoSupport.filterResolvableGooglePhotosSpecs { false }
        assertTrue(resolvable.isEmpty())
    }

    @Test
    fun extractPickedImageUriReturnsNullWhenCancelledOrMissingData() {
        assertNull(CallingCardPhotoSupport.extractPickedImageUri(Activity.RESULT_CANCELED, null))
        assertNull(CallingCardPhotoSupport.extractPickedImageUri(Activity.RESULT_OK, null))
    }
}
