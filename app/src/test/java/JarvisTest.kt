package vn.jarvis.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.provider.MediaStore
import org.robolectric.Shadows.shadowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "vi-rVN")
class JarvisTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun galleryAndFilePicker() {
        ui.onNodeWithText("Camera AI").performScrollTo().performClick()
        ui.onNodeWithText("Chọn ảnh từ Tệp").assertExists()
        val picker = Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*")
        val handler = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                name = "Picker"
                packageName = "com.android.providers.media"
            }
        }
        shadowOf(ui.activity.packageManager).addResolveInfoForIntent(picker, handler)
        ui.onNodeWithText("Thư viện").performScrollTo().performClick()
        ui.waitForIdle()
        ui.onNodeWithText("Không mở được", substring=true).assertDoesNotExist()
        val intent = checkNotNull(shadowOf(ui.activity).nextStartedActivityForResult).intent
        org.junit.Assert.assertEquals(MediaStore.ACTION_PICK_IMAGES, intent.action)
        org.junit.Assert.assertEquals("image/*", intent.type)
    }

    @Test fun importModelOpensDocumentPicker() {
        ui.onNodeWithText("Mô hình").performClick()
        ui.onNodeWithText("Nhập GGUF").performClick()
        ui.waitForIdle()
        val intent = checkNotNull(shadowOf(ui.activity).nextStartedActivityForResult).intent
        org.junit.Assert.assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
    }

    @Test fun editQuestionDoesNotSendAutomatically() {
        val vm = androidx.lifecycle.ViewModelProvider(ui.activity)[ChatModel::class.java]
        ui.runOnIdle {
            vm.page = Page.Chat
            vm.lines.add(Line(true, "Câu hỏi cũ"))
            vm.lines.add(Line(false, "Phản hồi"))
        }
        ui.onNodeWithText("Sửa và hỏi lại").performClick()
        ui.runOnIdle {
            org.junit.Assert.assertEquals("Câu hỏi cũ", vm.input)
            org.junit.Assert.assertFalse(vm.busy)
        }
    }

    @Test fun offlineDownloadRequiresConfirmation() {
        ui.onNodeWithText("Mô hình").performClick()
        ui.onNodeWithText("Qwen3 1.7B • Q8_0").performScrollTo().performClick()
        ui.onNodeWithText("Cho phép kết nối Hugging Face", substring=true).assertExists()
        ui.onNodeWithText("Hủy").performClick()
        ui.onNodeWithText("OFFLINE", substring=true).assertExists()
    }

    @Test fun fluxRequiresAdditionalFiles() {
        ui.onNodeWithText("Vẽ và sửa ảnh").performScrollTo().performClick()
        ui.onNodeWithText("FLUX.1").performClick()
        ui.onNodeWithText("T5 XXL").assertExists()
        ui.onNodeWithText("CLIP-L").assertExists()
        ui.onNodeWithText("VAE").assertExists()
        ui.onNodeWithText("Giới hạn RAM • 20 GB").assertExists()
        ui.onNodeWithText("Vẽ ảnh").assertIsNotEnabled()
    }

    @Test fun gameWithNoModelRoutesToImport() {
        ui.onNodeWithText("Code và game").performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performTextInput("Đua xe")
        ui.onNodeWithText("Yêu cầu AI tạo").performScrollTo().performClick()
        ui.onNodeWithText("Nhập GGUF").assertExists()
        val vm = androidx.lifecycle.ViewModelProvider(ui.activity)[ChatModel::class.java]
        ui.runOnIdle {
            org.junit.Assert.assertTrue(vm.input.contains("HTML5") && vm.input.contains("Đua xe"))
        }
    }
}
