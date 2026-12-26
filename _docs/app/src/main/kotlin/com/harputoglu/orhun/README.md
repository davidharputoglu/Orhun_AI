[Documentation Home](../../../../../../../README.md) > [app](../../../../../../README.md) > [src](../../../../../README.md) > [main](../../../../README.md) > [kotlin](../../../README.md) > [com](../../README.md) > [harputoglu](../README.md) > [orhun](./README.md) > **orhun**

---

# 📁 orhun

> **Purpose:** Host the application-level Kotlin sources for the Orhun app, including the main application entry, UI entry points, and feature subpackages that implement AI integration, IME, networking, services, and widgets.
> 

![Organization: Feature Based](https://img.shields.io/badge/Organization-Feature_Based-blue)

## 📑 Table of Contents


- [Overview](#overview)
- [Subdirectories](#subdirectories)
- [Dependencies](#dependencies)
- [Architecture Notes](#architecture-notes)

---

## Overview

This directory is the primary Kotlin source root for the Orhun application module. At the root it contains top-level application code (for example OrhunApp.kt listed among root files) that ties together app lifecycle and initialization, while numerous feature-focused subpackages implement the runtime pieces of the app. The root-level files provide the application entry and global wiring, and the subdirectories contain grouped functionality such as AI selection/configuration, UI screens, input method editor code, networking, services, receivers, domain/data layers, casting support, utilities, and widgets.

Two documented subdirectories demonstrate the organization: the ai/ directory centralizes online LLM selection and configuration logic (with a documented OnlineLlm.kt at its root) to enable optional OpenAI-style chat/completions services. The ui/ directory contains the main Activity and Compose screen components (HomeActivity.kt and AssistantScreen.kt) that form the app's user-facing surfaces. Together, root-level initialization, the ui entry points, and the specialized subpackages collaborate to provide a complete runtime: the app entry configures global components, the UI exposes the assistant and home flows, and the other subpackages provide the underlying services, data, and integrations required by those flows.


### File Organization

Files are organized into feature-focused subpackages (ai, ui, cast, data, domain, ime, net, receiver, service, util, widget). Root-level Kotlin files (such as the app entry) live at the package root while individual features and concerns are grouped into their own subdirectories to keep UI, AI integration, networking, and platform services separated and discoverable.

## 📂 Subdirectories

This directory contains the following subdirectories:

### [📁 ai](./ai/README.md)

**Purpose:** Houses AI-related runtime selection and configuration code, centralizing choices for optional online LLM services compatible with OpenAI-style chat/completions APIs.

![Files: 1](https://img.shields.io/badge/Files-1-blue)

---

### [📁 ui](./ui/README.md)

**Purpose:** Contains UI entry points and screen components for the app's user-facing interfaces, including the home activity and the conversational assistant surface.

![Files: 2](https://img.shields.io/badge/Files-2-blue)

---

### [📁 cast](./cast/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---

### [📁 data](./data/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---

### [📁 domain](./domain/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---

### [📁 ime](./ime/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---

### [📁 net](./net/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---

### [📁 receiver](./receiver/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---

### [📁 service](./service/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---

### [📁 util](./util/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---

### [📁 widget](./widget/README.md)

**Purpose:** 

![Files: 0](https://img.shields.io/badge/Files-0-blue)

---
## Dependencies

### Internal Dependencies

| Dependency | Usage |
| --- | --- |
| `ui` | Provides the user-facing entry points and screens that depend on AI, service, and data subpackages. |
| `ai` | Supplies runtime LLM selection/configuration used by UI and service components that need conversational AI features. |
| [service / net / data](../service / net / data.md) | Support runtime services, network calls, and data access required by the application flows (grouped under their respective subpackages). |

## Architecture Notes

- Feature-based organization: responsibilities are grouped into subpackages (ai, ui, net, etc.) to keep concerns modular and discoverable.
- AI integration is centralized under ai/ to ensure a single place for configuring optional online LLM providers that follow OpenAI-style APIs.
- UI entry points are kept at ui/ so the surface components and Activity launch points are easy to locate and modify independently of backend services.

---

## Navigation

**↑ Parent Directory:** [Go up](../README.md)
**🔗 Related:** [ai](./ai/README.md) • [ui](./ui/README.md) • [cast](./cast/README.md) • [data](./data/README.md) • [domain](./domain/README.md)

---

*Generated by Woden Docbot*