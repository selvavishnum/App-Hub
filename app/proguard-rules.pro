# Components in the manifest are kept by the build itself.
# The two calls by reflection (requestRebind, requestPinAppWidget) reach platform classes, which are never renamed.
# Keep line numbers in crash reports.
-keepattributes SourceFile,LineNumberTable
