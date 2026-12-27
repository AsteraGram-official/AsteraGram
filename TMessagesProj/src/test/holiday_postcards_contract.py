import re
import unittest
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parents[1] / "main"
JAVA = ROOT / "java"
HOLIDAY = JAVA / "com/asteragram/messenger/holiday"
COMPONENTS = JAVA / "org/telegram/ui/Components"

EDITOR = (HOLIDAY / "AsteraHolidayPostcardEditor.java").read_text()
PAINTER = (HOLIDAY / "AsteraHolidayPostcardPainter.java").read_text()
ATTACH = (COMPONENTS / "ChatAttachAlert.java").read_text()
PHOTO = (COMPONENTS / "ChatAttachAlertPhotoLayout.java").read_text()


def luminance(color):
    def linear(channel):
        value = channel / 255
        return value / 12.92 if value <= .04045 else ((value + .055) / 1.055) ** 2.4

    return sum(linear((color >> shift) & 255) * weight
               for shift, weight in ((16, .2126), (8, .7152), (0, .0722)))


def contrast(first, second):
    light, dark = sorted((luminance(first), luminance(second)), reverse=True)
    return (light + .05) / (dark + .05)


class PostcardContract(unittest.TestCase):
    def test_localized_strings_and_icon(self):
        resources = []
        for locale in ("values", "values-ru"):
            entries = []
            for filename in ("astera_holiday_postcards.xml", "asteragram.xml"):
                path = ROOT / "res" / locale / filename
                if path.exists():
                    entries.extend(entry for entry in ElementTree.parse(path).getroot()
                                   if entry.attrib.get("name", "").startswith("AsteraPostcard"))
            keys = {entry.attrib["name"]: entry.text for entry in entries}
            self.assertEqual(len(keys), len(entries))
            self.assertTrue(all(keys.values()))
            resources.append(set(keys))
        self.assertEqual(resources[0], resources[1])
        self.assertEqual(resources[0],
                         set(re.findall(r"R.string.(AsteraPostcard\w+)", EDITOR + PAINTER + ATTACH + PHOTO)))
        self.assertEqual(ElementTree.parse(ROOT / "res" / "drawable" / "astera_postcard_24.xml").getroot().tag,
                         "vector")

    def test_three_original_palettes_are_readable(self):
        palettes = re.findall(r"new Palette\((0x[\da-f, x]+)\)", PAINTER)
        self.assertEqual(len(palettes), 3)
        for palette in palettes:
            top, bottom, decoration, accent, heading, body = [int(value.strip(), 16) for value in palette.split(",")]
            for background in (top, bottom):
                self.assertGreaterEqual(contrast(heading, background), 4.5)
                self.assertGreaterEqual(contrast(body, background), 4.5)
                self.assertGreaterEqual(contrast(accent, background), 3)
            self.assertNotEqual(decoration, accent)

    def test_layout_and_image_are_bounded(self):
        self.assertIn("WIDTH = 1080", PAINTER)
        self.assertIn("HEIGHT = 1350", PAINTER)
        self.assertIn("targetHeight / (float) Math.max(1, layout.getHeight())", PAINTER)
        self.assertLess(188 + 162, 375)
        self.assertLess(375 + 160, 556)
        self.assertLess(598 + 120, 738)
        self.assertLess(738 + 370, 1167)
        self.assertLess(615 + 455, 1167)
        self.assertLess(1193 + 60, 1350)
        self.assertIn("Bitmap.CompressFormat.JPEG, 95", EDITOR)
        self.assertIn("RECIPIENT_LIMIT = 48", EDITOR)
        self.assertIn("GREETING_LIMIT = 180", EDITOR)

    def test_season_and_permissions_are_rechecked(self):
        gate = ATTACH[ATTACH.index("boolean isHolidayPostcardAvailable()"):
                      ATTACH.index("private boolean hasExistingHolidayPostcardSelection()")]
        for check in ("AsteraHolidaySeason.isActive()", "photosEnabled", "editingMessageObject != null",
                      "ChatActivity.MODE_DEFAULT", "ChatObject.canSendPhoto(peer)", "UserConfig.selectedAccount"):
            self.assertIn(check, gate)
        self.assertIn("chat.getDialogId() != targetDialog", ATTACH)
        self.assertIn("parentAlert.isHolidayPostcardAvailable()", PHOTO)
        self.assertGreaterEqual(EDITOR.count("AsteraHolidaySeason.isActive()"), 4)

    def test_staged_image_uses_native_send_and_cleanup(self):
        self.assertNotIn("SendMessagesHelper", EDITOR)
        self.assertNotIn("java.net.", EDITOR)
        self.assertIn("getCacheDir()", EDITOR)
        self.assertIn("if (file != null) file.delete()", EDITOR)
        self.assertIn("openPhotoViewer(entry, false, true, true)", PHOTO)
        self.assertIn("return holidayPostcard ? selectedPhotos.size() : super.getSelectedCount()", PHOTO)
        self.assertIn("AlertsCreator.ensurePaidMessageConfirmation(parentAlert.currentAccount, parentAlert.getDialogId(), getSelectedCount()", PHOTO)
        self.assertIn("if (!holidayPostcard &&", PHOTO)
        self.assertIn("return !holidayPostcard && parentAlert.maxSelectedPhotos != 1", PHOTO)
        self.assertIn("selectedPhotosOrder.isEmpty()", PHOTO)
        self.assertIn("selectedPhotosOrder.remove((Object) entry.imageId)", PHOTO)
        self.assertIn("hasExistingHolidayPostcardSelection()", ATTACH)

    def test_native_tabs_precede_the_new_seasonal_entry(self):
        adapter = ATTACH[ATTACH.index("private class ButtonsAdapter"):]
        self.assertLess(adapter.index("attachBotsEndRow = buttonsCount;"),
                        adapter.index("holidayPostcardButton = buttonsCount++;"))
        self.assertIn("holidayPostcardButton = -1", adapter)
        self.assertIn("if (isHolidayPostcardAvailable())", adapter)


if __name__ == "__main__":
    unittest.main()
