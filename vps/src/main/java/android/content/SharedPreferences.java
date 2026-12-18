package android.content;

import java.util.Set;

/** The subset of SharedPreferences the shared bot code uses. */
public interface SharedPreferences {
    String getString(String key, String defValue);

    boolean getBoolean(String key, boolean defValue);

    Set<String> getStringSet(String key, Set<String> defValues);

    Editor edit();

    interface Editor {
        Editor putString(String key, String value);

        Editor putBoolean(String key, boolean value);

        Editor putStringSet(String key, Set<String> values);

        Editor remove(String key);

        void apply();

        boolean commit();
    }
}
