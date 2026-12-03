# NeptunSystems – Maven Build

## Build
Requires Java 21 and Maven 3.9+.

```bash
mvn clean package
```

GitHub Actions runs the same command and uploads all plugin JARs as one workflow artifact.

## Included source modules
- NeptunSimpleVerse (from the supplied SimpleVerse0 source)
- NeptunCore
- NeptunWorlds
- NeptunGuard (own renamed build of the supplied NeptunRules source)
- NeptunCrates (existing supplied source)
- NeptunChat
- NeptunAccess (commands per world category, plus feature switches)
- NeptunBook (write a book, `/book add rules` creates `/rules`)
- NeptunClans
- NeptunPets
- NeptuneMessages
- NeptuneCommandWhitelist
- NeptunTab (new original MiniMessage implementation; per-world header/footer)

## Important
This is a Maven multi-module build. It produces separate Paper plugin JARs in one GitHub Actions artifact, not one single Paper plugin JAR. Paper plugins have their own `plugin.yml` entry point; merging multiple `JavaPlugin` entry points into one JAR requires a deliberate refactor of their lifecycle and command registration. No third-party JARs or decompiled third-party sources are included.

`NeptunGuard` is based on the user's own `NeptunRules` source, renamed as a separate plugin. `NeptunTab` is new source code; the old TAB configuration is not executable Java source and must be translated into NeptunTab's config format.

## NeptunBook

1. `/book add rules` gives you a Book and Quill. Write your text (use `&c`, `&l` ... for colors), keep the book in your hand and run `/book add rules` again.
2. Now everybody can use `/rules` and the book opens. `&` color codes work in the text.
3. `/book edit rules` gives you the book with the current text. Change it, keep it in your hand and run `/book edit rules` again to save.
4. `/book delete rules` removes the command. `/book list` shows all books.
5. Which commands players may use is decided in `/naccess` (the plugin is called NeptunBook). Switch the feature off per category in `/naccess` -> category -> Features.

## Features per category

`/naccess` -> a category -> **Features** switches extra features on or off for the worlds of that category:
`book-commands` (NeptunBook) and `hidden-killer-name` (NeptunCore: an invisible killer shows as scrambled text in the death message, set the text in `NeptunCore/modules/unknownkiller/config.yml`). Features are on everywhere until you switch them off.

## GitHub

Push the repository. Every push builds all plugins (Actions -> latest run -> Artifacts -> `NeptunSystems-Plugin-JARs`).
For a release: `git tag v1.0.0` and `git push origin v1.0.0`. The JARs are attached to the release automatically.
