# jaudiotagger (tag editor) builds ID3 frame bodies by class name, so keep it whole.
-keep class org.jaudiotagger.** { *; }
# Desktop-only paths in jaudiotagger that Android never takes (AndroidArtwork is used instead).
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
-dontwarn java.beans.**
