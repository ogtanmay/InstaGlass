<div align="center">

<br/>
<br/>

<img src="docs/media/logo.png" alt="InstaGlass app icon" width="180" />

# InstaGlass

### iOS 26 liquid glass, inside Instagram

<br/>

[![Latest release](https://img.shields.io/github/v/release/maciasdav/InstaGlass?style=for-the-badge&labelColor=0d1117)](https://github.com/maciasdav/InstaGlass/releases)
[![License](https://img.shields.io/github/license/maciasdav/InstaGlass?style=for-the-badge&labelColor=0d1117)](LICENSE)
[![Downloads](https://img.shields.io/github/downloads/maciasdav/InstaGlass/total?style=for-the-badge&labelColor=0d1117&cacheSeconds=3600)](https://github.com/maciasdav/InstaGlass/releases)

<br/>

[**Download**](#download) · [**Features**](#features) · [**Setup**](#setup) · [**Credits**](#credits) · [**Disclaimer**](#disclaimer)

</div>

> [!IMPORTANT]
> InstaGlass is not affiliated with, endorsed by, or connected to Instagram or Meta in any way. It works on **non-root** phones via **LSPatch** and on **rooted** phones via **LSPosed / Vector**. Use it at your own discretion.

---

<div align="center">

<img src="docs/media/banner.png" alt="InstaGlass" width="100%" />

<h1><a id="features"></a>Features</h1>

<table>
  <tr>
    <td width="50%" valign="top">

#### The glass
- **Floating bar** — your feed scrolls under a capsule of real glass.
- **A lens that bends light** at the edges, just like iOS 26.
- **Glass over videos and Reels**, not only photos.
- **Shrinks while you scroll**, comes back when you scroll up.
- **Side rail on tablets**, with its own glass capsule.

#### The pill
- **Slides between tabs** with spring physics.
- **Drag it** with your finger to switch tabs.
- **Never freezes**, even when Instagram is busy loading a tab.

    </td>
    <td width="50%" valign="top">

#### The app & in-app menu
- **Works without root** — supports **LSPatch** with bidirectional companion sync and an **in-app liquid glass menu** (long-press the **Explore** tab inside Instagram).
- **Tune everything live** — blur, tint, lens, size, pill and more, with a live preview.
- **Two styles** — HyperOS (Miuix) or Material 3 Expressive.
- **Make it yours** — light, dark or AMOLED, wallpaper colors or your own color.
- **One tap to restart Instagram** (root `su` or App Info Force Stop fallback on non-root).

#### Safe by design
- **Only visual** — it never touches your account, your data or the network.
- **If something breaks, it steps aside** — Instagram keeps working.

    </td>
  </tr>
</table>

<img src="docs/media/pill.gif" alt="The pill sliding between tabs" width="32%" />
<img src="docs/media/scroll.gif" alt="The bar shrinking on scroll" width="32%" />
<img src="docs/media/app.gif" alt="The InstaGlass app" width="32%" />

</div>

---

<div align="center">

<h1><a id="download"></a>Download</h1>

Grab the latest APK from the [**Releases**](https://github.com/maciasdav/InstaGlass/releases) page.

</div>

---

<div align="center">

<h1><a id="setup"></a>Setup</h1>

</div>

### Non-Root Setup (LSPatch — like InstaEclipse)
1. Install the **InstaGlass** APK and **LSPatch** (e.g. JingMatrix LSPatch).
2. In **LSPatch**, patch a clean Instagram APK (**Local** or **Embedded** mode; enable **Inject loader dex**), uninstall the unpatched Instagram, and install the patched APK.
3. In **LSPatch → Apps → Instagram → Module Scope**, enable **InstaGlass** (skip if you embedded InstaGlass directly into the APK).
4. Open **Instagram**:
   - **Long-press the Explore (Search) tab** inside Instagram anytime to open the **in-app liquid glass menu** and tune everything live.
   - Or tune settings in the **InstaGlass** app — changes sync automatically via the companion `ContentProvider`, and tapping **Restart Instagram** opens Instagram's App Info screen so you can tap **Force stop** when needed.

### Root Setup (LSPosed / Vector)
1. Install the APK.
2. In **LSPosed** or **Vector**, enable **InstaGlass** and tick **Instagram**.
3. Open **InstaGlass** and tap **Restart Instagram**.

Requires **Android 13 or newer**.

---

<div align="center">

<h1><a id="credits"></a>Credits</h1>

Preview photos by [**@mha.mahamek**](https://www.instagram.com/mha.mahamek).

[Miuix](https://github.com/compose-miuix-ui/miuix) · [KernelSU](https://github.com/tiann/KernelSU) · [LSPosed](https://github.com/JingMatrix/LSPosed) · [Kyant0/backdrop](https://github.com/Kyant0/backdrop)

Made by [**David Macias**](https://github.com/maciasdav).

</div>

---

<div align="center">

<h1><a id="disclaimer"></a>Disclaimer</h1>

InstaGlass is an independent, personal project. It is **not** associated with Instagram, Meta, or any of their parent companies.

</div>

---

<div align="center">

<h1><a id="license"></a>License</h1>

**MIT**. See [LICENSE](LICENSE). The glass shaders come from [Kyant0/backdrop](https://github.com/Kyant0/backdrop) (Apache 2.0) and the preview photos belong to @mha.mahamek — see [NOTICE](NOTICE).

</div>
