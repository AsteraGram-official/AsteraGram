/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.utils.text;

public final class FileNameUtils {

    private FileNameUtils() {
    }

    public static String fileNameFromUserString(String name) {
        StringBuilder result = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            boolean bad = ch < 32
                    || ch == '‎' || ch == '‏'
                    || ch == '‪' || ch == '‫' || ch == '‭' || ch == '‮'
                    || ch == '⁦' || ch == '⁧'
                    || ch == '/' || ch == '\\' || ch == '<' || ch == '>' || ch == ':'
                    || ch == '"' || ch == '|' || ch == '?' || ch == '*';
            result.append(bad ? '_' : ch);
        }
        int length = result.length();
        if (length == 0 || result.charAt(length - 1) == ' ' || result.charAt(length - 1) == '.') {
            result.append('_');
        }
        return result.toString();
    }
}
