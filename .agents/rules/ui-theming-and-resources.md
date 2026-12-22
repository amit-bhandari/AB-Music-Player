---
trigger: glob
globs: "app/src/main/res/**/*.xml, app/src/main/java/**/activity/**, app/src/main/java/**/adapter/**, app/src/main/java/**/UIElementHelper/**"
description: "UI, theming, dialog, font, and Android XML resource conventions for AB-Music-Player."
---

# UI, Theming & Resource Rules

- **Theme-adaptive colors:** The app supports 22 user-selectable gradient themes (`ColorHelper.getNumberOfThemes()`). Use `ColorHelper` helpers (`getGradientDrawable()`, `getThemeAccentColor()`, `getPrimaryTextColor()`, `getSecondaryTextColor()`, `getWidgetColor()`, etc.) instead of hardcoding colors that may clash with dark or light gradient themes.
- **Dialogs:** Use `MyDialogBuilder` (rather than raw `AlertDialog` or `MaterialDialog.Builder`) so dialogs automatically get the app typeface, window animations, and dark gradient background.
- **Fonts:** Activities rely on `ViewPumpContextWrapper.wrap(newBase)` in `attachBaseContext` so Calligraphy3 applies the user's selected font. Preserve this when adding or modifying activities.
- **Strings & resources:** Keep user-visible text in `app/src/main/res/values/strings.xml` rather than hardcoding literals in XML layouts or Java/Kotlin. (`MissingTranslation` lint is disabled; English `values/strings.xml` is the source of truth.)
- **View IDs & ButterKnife:** Several activities/adapters use ButterKnife `@BindView` alongside standard `findViewById` and ViewBinding. Before renaming or removing a layout view ID, check all Java/Kotlin references across the repo.
- **Orientation & window insets:** Most activities declare `android:screenOrientation="portrait"` and transparent gradient status/nav bars via `ColorHelper.setStatusBarGradiant(this)`. Keep edge-to-edge/inset behavior consistent when editing activity layouts.
