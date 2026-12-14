<img src="assets/icon.svg" width="64" height="64" alt="">

# MultiKey

Client-side Minecraft mod for 1.21.11. Compatible with Fabric, Quilt, Forge, and NeoForge. MultiKey extends the default Minecraft control scheme to add full support for complex keybinds. This includes modified keybinds (e.g. Ctrl + Q, Shift + Alt + F), multiple binds for a control, and chorded keybinds (e.g. CTRL + K -> CTRL + D).

> [!WARNING]
> This mod was created originally to provide control support for a Forge modpack with a lot of controls for mods. LLMs were used add support for other modloaders.

## Configuration

```
chordTimeoutMs: How long a chord waits before quitting
showChordHint: whether to display the hint for an active chord
```

```json
{
  "multikey_profile": 1,
  "name": "PvP",
  "bindings": {
    "key.drop": ["key.keyboard.q", "ctrl+key.keyboard.q"],
    "key.mymod.action": ["ctrl+key.keyboard.k ctrl+key.keyboard.d"],
    "key.jump": []
  }
}
```

A binding is a space-separated list of strokes. A stroke is a string with zero or more modifiers (`ctrl`, `shift`, `alt`, `super`), each followed by `+`, and then a vanilla key name (`key.keyboard.*`, `key.mouse.*`). 

An unbound control should be represented with an empty list (`[]`)

### Default bindings for mod developers

Add `META-INF/multikey/defaults.json` to your mod jar.

```json
{
  "defaults": {
    "key.mymod.open_menu": ["ctrl+key.keyboard.m"],
    "key.mymod.quick_action": ["ctrl+key.keyboard.k ctrl+key.keyboard.d", "key.mouse.5"],
    "key.mymod.rarely_used": []
  }
}
```

## Compatibility

- MultiKey replaces the Controls screen and is incompatible with mods that do the same, like Amecs. 
- MultiKey overrides the controls for the F3 screen to fully represent the proper chord.
- Uninstalling MultiKey will revert controls back to what is in options.txt, that is, it will likely revert to your previous keybinds before installing multikey.
- Before 1.21.11 the F3 debug combos are not key mappings, so MultiKey does not rebind them there.

## Supported versions

| Branch | Fabric / Quilt | Forge | NeoForge |
|---|---|---|---|
| `mc/26.4` | 26.4 | 26.4 | 26.4 |
| `mc/26.3` | 26.3 | 26.3 | 26.3 |
| `mc/26.2` | 26.2 | 26.2 | 26.2 |
| `mc/26.1.2` | 26.1 – 26.1.2 | 26.1 – 26.1.2 | 26.1 – 26.1.2 |
| `main` | 1.21.11 | 1.21.11 | 1.21.11 |
| `mc/1.21.10` | 1.21.9 – 1.21.10 | 1.21.9 – 1.21.10 | 1.21.9 – 1.21.10 |
| `mc/1.21.8` | 1.21.6 – 1.21.8 | 1.21.6 – 1.21.8 | 1.21.6 – 1.21.8 |
| `mc/1.21.5` | 1.21.5 | 1.21.5 | 1.21.5 |
| `mc/1.21.4` | 1.21.4 | 1.21.4 | 1.21.4 |
| `mc/1.21.3` | 1.21.2 – 1.21.3 | 1.21.3 | 1.21.2 – 1.21.3 |
| `mc/1.21.1` | 1.21 – 1.21.1 | 1.21.1 | 1.21.1 |
| `mc/1.20.6` | 1.20.5 – 1.20.6 | 1.20.6 | 1.20.6 |
| `mc/1.20.4` | 1.20.3 – 1.20.4 | 1.20.4 | 1.20.4 |
| `mc/1.20.2` | 1.20.2 | 1.20.2 | – |
| `mc/1.20.1` | 1.20 – 1.20.1 | 1.20.1 | 1.20.1 (Forge jar) |


Based on [MultiLoader Template](https://github.com/jaredlll08/MultiLoader-Template). 

## License

MIT
