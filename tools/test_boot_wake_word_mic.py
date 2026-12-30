#!/usr/bin/env python3
"""Test réel du redémarrage du mot d'activation sur Android 13+.

À lancer sur un émulateur de test avec l'APK debug :
    python3 tools/test_boot_wake_word_mic.py

Le script réinitialise les données de l'application (pm clear), active le mot
d'activation avec un faux modèle Vosk, accorde le micro et les notifications,
puis redémarre vraiment l'appareil (adb reboot). Il vérifie que :
- après le boot, la notification de relance est affichée et aucun service ne
  démarre en arrière-plan (pas de capacité micro pour le processus) ;
- le toucher de la notification dans le volet ouvre WakeWordBootActivity ;
- le vrai WakeWordService passe au premier plan et Android accorde la capacité
  micro (M) à son processus, sans avertissement de refus du micro.

Contrairement à un test instrumenté (qu'Android marque lui-même comme premier
plan avec la capacité micro), ce test observe un vrai redémarrage sans
instrumentation.
"""

from __future__ import annotations

import argparse
import base64
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "com.harputoglu.orhun"
BOOT_NOTIFICATION_ID = 4422
SERVICE_NOTIFICATION_ID = 4421
BOOT_CHANNEL = "orhun_wake_boot"
WAKE_SERVICE = ".service.WakeWordService"
MODEL_DIR = "files/vosk/vosk-model-small-fr-0.22"
PREFS_PATH = "shared_prefs/orhun_prefs.xml"
PREFS_XML = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="wake_word_enabled" value="true" />
    <string name="wake_word">Orhun</string>
    <boolean name="incognito" value="false" />
</map>
"""
UI_DUMP = "/sdcard/orhun_window_dump.xml"
# Textes de la notification de relance (titre, texte et action) dans les langues de l'app.
TAP_TEXTS = {
    "Mot d’activation en pause",
    "Touchez pour relancer l’écoute du mot d’activation.",
    "Relancer",
    "Wake word is paused",
    "Tap to restart wake word listening.",
    "Restart",
    "Uyandırma sözcüğü duraklatıldı",
    "Uyandırma sözcüğü dinlemeyi yeniden başlatmak için dokunun.",
    "Yeniden başlat",
    "Активация сөзі кідіртілді",
    "Активация сөзін тыңдауды қайта бастау үшін түртіңіз.",
    "Қайта бастау",
    "Palabra de activación en pausa",
    "Toca para reanudar la escucha de la palabra de activación.",
    "Reanudar",
}


class Failure(RuntimeError):
    pass


class Adb:
    def __init__(self, exe: str, serial: str | None) -> None:
        self.base = [exe] + (["-s", serial] if serial else [])

    def _run(
        self,
        args: list[str],
        *,
        timeout: int = 60,
        check: bool = True,
        data: bytes | None = None,
    ) -> subprocess.CompletedProcess[bytes]:
        command = self.base + args
        try:
            proc = subprocess.run(
                command,
                input=data,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                timeout=timeout,
            )
        except FileNotFoundError as exc:
            raise Failure(f"adb introuvable : {self.base[0]}") from exc
        except subprocess.TimeoutExpired as exc:
            raise Failure(f"adb {' '.join(args)} : délai dépassé") from exc
        if check and proc.returncode != 0:
            out = proc.stdout.decode("utf-8", "replace")
            err = proc.stderr.decode("utf-8", "replace")
            raise Failure(f"adb {' '.join(args)} a échoué ({proc.returncode}) :\n{out}\n{err}")
        return proc

    def shell(self, command: str, *, timeout: int = 60, check: bool = True) -> str:
        return self._run(["shell", command], timeout=timeout, check=check).stdout.decode(
            "utf-8", "replace"
        )

    def exec_out(
        self,
        command: str,
        *,
        timeout: int = 60,
        check: bool = True,
        data: bytes | None = None,
    ) -> str:
        return self._run(["exec-out", command], timeout=timeout, check=check, data=data).stdout.decode(
            "utf-8", "replace"
        )

    def run(self, *args: str, timeout: int = 60, check: bool = True) -> str:
        return self._run(list(args), timeout=timeout, check=check).stdout.decode("utf-8", "replace")


def wait_until(description: str, probe, timeout: float, interval: float = 0.25):
    deadline = time.monotonic() + timeout
    last_error: Exception | None = None
    while time.monotonic() < deadline:
        try:
            value = probe()
            if value:
                return value
        except Failure as exc:
            last_error = exc
        time.sleep(interval)
    detail = f" ({last_error})" if last_error else ""
    raise Failure(f"Délai dépassé : {description}{detail}")


def app_process_block(dump: str) -> str | None:
    """Bloc dumpsys du processus principal de l'application (sans les processus instrumentés)."""
    lines = dump.splitlines()
    marker = f":{PKG}/"
    start = next(
        (
            i
            for i, line in enumerate(lines)
            if line.strip().startswith("*APP*") and marker in line
        ),
        None,
    )
    if start is None:
        return None
    block: list[str] = []
    for line in lines[start + 1 :]:
        if line.lstrip().startswith("*"):
            break
        block.append(line)
    return "\n".join(block)


def capability_of(block: str | None) -> str | None:
    match = re.search(r"curCapability=(\S+)", block or "")
    return match.group(1) if match else None


def service_is_foreground(dump: str) -> bool:
    for record in dump.split("ServiceRecord{")[1:]:
        if WAKE_SERVICE in record and "isForeground=true" in record:
            return True
    return False


def notifications_dump(adb: Adb) -> str:
    return adb.shell("dumpsys notification --noredact", timeout=30)


def notification_present(dump: str, notification_id: int) -> bool:
    needle = f"id={notification_id}"
    for line in dump.splitlines():
        if "NotificationRecord(" in line and PKG in line and needle in line:
            return True
    # Certaines versions coupent le compte rendu sur plusieurs lignes.
    return bool(re.search(rf"NotificationRecord\([^\n]*{re.escape(PKG)}[^\n]*", dump)) and bool(
        re.search(rf"NotificationRecord\([^\n]*\b{needle}\b[^\n]*", dump)
    )


def mic_denial_warning_log(adb: Adb) -> str:
    output = adb.shell(
        f"logcat -d | grep -F 'can not have location/camera/microphone access: service {PKG}'",
        timeout=30,
        check=False,
    )
    return output.strip()


def read_ui(adb: Adb) -> ET.Element:
    last: Exception | None = None
    for _ in range(4):
        try:
            adb.shell(f"uiautomator dump {UI_DUMP}", timeout=30)
            xml = adb.exec_out(f"cat {UI_DUMP}", timeout=15)
            if xml.strip():
                return ET.fromstring(xml)
        except (Failure, ET.ParseError) as exc:
            last = exc
        time.sleep(1)
    raise Failure(f"Impossible de lire le volet des notifications : {last}")


def tap_point_for(root: ET.Element) -> tuple[int, int, str] | None:
    nodes = list(root.iter("node"))
    # D'abord un texte exact, puis un titre partiel (langue inconnue ou texte coupé).
    for exact in (True, False):
        for node in nodes:
            text = node.attrib.get("text", "").strip()
            if not text:
                continue
            matches = text in TAP_TEXTS if exact else any(
                known in text for known in ("activation en pause", "Wake word is paused",
                                            "Uyandırma sözcüğü duraklatıldı", "Активация сөзі кідіртілді",
                                            "Palabra de activación en pausa")
            )
            if not matches:
                continue
            bounds = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
            if not bounds:
                continue
            x1, y1, x2, y2 = map(int, bounds.groups())
            return (x1 + x2) // 2, (y1 + y2) // 2, text
    return None


def put_app_file(adb: Adb, remote_path: str, content: str) -> None:
    payload = base64.b64encode(content.encode("utf-8")).decode("ascii")
    adb.shell(
        f"run-as {PKG} sh -c 'echo {payload} | base64 -d > {remote_path}'",
        timeout=30,
    )


def setup_app(adb: Adb) -> None:
    adb.shell(f"pm clear {PKG}", timeout=30)
    adb.shell(f"pm grant {PKG} android.permission.RECORD_AUDIO", timeout=30)
    adb.shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", timeout=30)
    adb.shell(f"appops set {PKG} POST_NOTIFICATION allow", timeout=30, check=False)
    # Comme sur le téléphone : l'app a déjà le droit d'affichage par-dessus.
    # Sur Android 13+, la relance au boot doit quand même passer par la notification.
    adb.shell(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow", timeout=30, check=False)
    adb.shell(
        f"run-as {PKG} mkdir -p shared_prefs {MODEL_DIR}/am {MODEL_DIR}/conf {MODEL_DIR}/graph",
        timeout=30,
    )
    put_app_file(adb, PREFS_PATH, PREFS_XML)
    prefs = adb.shell(f"run-as {PKG} cat {PREFS_PATH}", timeout=30)
    if 'name="wake_word_enabled" value="true"' not in prefs or 'name="wake_word">Orhun<' not in prefs:
        raise Failure("Les préférences du mot d'activation n'ont pas été écrites")
    # Premier lancement : sort l'app de l'état « arrêtée » pour qu'elle reçoive BOOT_COMPLETED.
    adb.shell(f"am start -W -n {PKG}/.ui.MainActivity", timeout=40, check=False)
    time.sleep(4)
    adb.shell("input keyevent KEYCODE_HOME", timeout=15)
    time.sleep(2)
    prefs = adb.shell(f"run-as {PKG} cat {PREFS_PATH}", timeout=30)
    if 'name="wake_word_enabled" value="true"' not in prefs:
        raise Failure("Le lancement de l'app a désactivé le mot d'activation")


def wait_for_reboot(adb: Adb, old_boot_id: str, timeout: float) -> str:
    adb.run("reboot", timeout=30, check=False)
    time.sleep(3)

    def probe() -> str | None:
        boot_id = adb.shell("cat /proc/sys/kernel/random/boot_id", timeout=10).strip()
        completed = adb.shell("getprop sys.boot_completed", timeout=10).strip()
        if completed == "1" and boot_id and boot_id != old_boot_id:
            return boot_id
        return None

    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            boot_id = probe()
            if boot_id:
                return boot_id
        except Failure:
            pass
        time.sleep(2)
    raise Failure("L'appareil n'a pas fini de redémarrer")


def run_test(adb: Adb, apk: Path, boot_timeout: float) -> None:
    print(f"Installation de {apk}…")
    adb.run("install", "-r", str(apk), timeout=120)
    sdk = adb.shell("getprop ro.build.version.sdk", timeout=15).strip()
    if not sdk.isdigit() or int(sdk) < 33:
        raise Failure(f"Android 13+ requis (API 33), appareil en API {sdk or '?'}")

    setup_app(adb)
    adb.shell("logcat -c", timeout=15, check=False)
    old_boot_id = adb.shell("cat /proc/sys/kernel/random/boot_id", timeout=15).strip()
    print(f"API {sdk} : redémarrage réel de l'appareil…")
    new_boot_id = wait_for_reboot(adb, old_boot_id, boot_timeout)
    print(f"Redémarrage confirmé (boot_id {old_boot_id[:8]} → {new_boot_id[:8]})")

    def boot_notification() -> bool:
        return notification_present(notifications_dump(adb), BOOT_NOTIFICATION_ID)

    wait_until("notification de relance après le boot", boot_notification, timeout=60, interval=1)
    time.sleep(1)
    boot_dump = notifications_dump(adb)
    if BOOT_CHANNEL not in boot_dump:
        raise Failure("La notification de relance n'utilise pas le canal orhun_wake_boot")
    print(f"Après boot : notification {BOOT_NOTIFICATION_ID} affichée (canal {BOOT_CHANNEL})")

    services = adb.shell(f"dumpsys activity services {PKG}", timeout=20)
    if WAKE_SERVICE in services:
        raise Failure("WakeWordService a démarré en arrière-plan au boot")
    print("Après boot : aucun WakeWordService lancé en arrière-plan")

    before_block = app_process_block(adb.shell(f"dumpsys activity processes {PKG}", timeout=20))
    before_cap = capability_of(before_block)
    if before_block is None:
        print("Après boot : processus déjà recyclé, capacité micro avant toucher non lisible")
    else:
        if before_cap and "M" in before_cap:
            raise Failure(f"Le processus a déjà le micro avant le toucher : {before_cap}")
        print(f"Après boot : capacité du processus = {before_cap or '?'} (pas de micro)")

    warning_before = mic_denial_warning_log(adb)
    if warning_before:
        raise Failure(f"Avertissement de refus du micro après le boot :\n{warning_before}")

    # Ouvre le volet et touche réellement la notification, comme l'utilisateur.
    adb.shell("input keyevent KEYCODE_WAKEUP", timeout=15, check=False)
    adb.shell("wm dismiss-keyguard", timeout=15, check=False)
    time.sleep(1)
    adb.shell("cmd statusbar expand-notifications", timeout=15)
    time.sleep(2)
    point = tap_point_for(read_ui(adb))
    if point is None:
        raise Failure("Notification de relance introuvable dans le volet")
    tap_x, tap_y, tapped_text = point
    adb.shell(f"input tap {tap_x} {tap_y}", timeout=15)
    print(f"Toucher de la notification : « {tapped_text} » ({tap_x},{tap_y})")

    def foreground_service() -> str | None:
        dump = adb.shell(f"dumpsys activity services {PKG}", timeout=20)
        return dump if service_is_foreground(dump) else None

    wait_until("WakeWordService au premier plan", foreground_service, timeout=15, interval=0.2)

    def mic_capability() -> tuple[str, str] | None:
        dump = adb.shell(f"dumpsys activity processes {PKG}", timeout=20)
        block = app_process_block(dump)
        cap = capability_of(block)
        if block and cap and "M" in cap and "mHasForegroundServices=true" in block:
            return cap, block
        return None

    capability, block = wait_until(
        "capacité micro (M) du processus du service", mic_capability, timeout=15, interval=0.2
    )
    print(f"Après toucher : WakeWordService au premier plan, capacité processus = {capability}")
    service_line = next(
        (line.strip() for line in foreground_service().splitlines() if "isForeground=true" in line),
        "",
    )
    if service_line:
        print(f"Après toucher : {service_line}")

    def service_notification() -> bool:
        return notification_present(notifications_dump(adb), SERVICE_NOTIFICATION_ID)

    wait_until("notification du service d'écoute", service_notification, timeout=8, interval=0.25)
    wait_until(
        "retrait de la notification de relance",
        lambda: not boot_notification(),
        timeout=8,
        interval=0.25,
    )
    print(
        f"Après toucher : notification {SERVICE_NOTIFICATION_ID} du service affichée, "
        f"notification {BOOT_NOTIFICATION_ID} retirée"
    )

    warning_after = mic_denial_warning_log(adb)
    if warning_after:
        raise Failure(f"Avertissement de refus du micro :\n{warning_after}")
    print("Aucun avertissement Android de refus du micro pour Orhun")


def cleanup(adb: Adb) -> None:
    for command in (
        "cmd statusbar collapse",
        f"am force-stop {PKG}",
        f"pm clear {PKG}",
    ):
        try:
            adb.shell(command, timeout=20, check=False)
        except Failure:
            pass


def main() -> int:
    root = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument(
        "--apk",
        default=os.environ.get("APK", str(root / "app/build/outputs/apk/debug/app-debug.apk")),
        help="APK debug à tester",
    )
    parser.add_argument("--adb", default=os.environ.get("ADB", "adb"), help="chemin d'adb")
    parser.add_argument("--serial", default=os.environ.get("ANDROID_SERIAL"), help="numéro de série adb")
    parser.add_argument("--boot-timeout", type=float, default=180, help="délai max du redémarrage (s)")
    args = parser.parse_args()

    apk = Path(args.apk)
    if not apk.is_file():
        print(f"APK introuvable : {apk} (lancer ./gradlew assembleDebug)", file=sys.stderr)
        return 1

    adb = Adb(args.adb, args.serial)
    try:
        run_test(adb, apk, args.boot_timeout)
    except Failure as exc:
        print(f"ÉCHEC : {exc}", file=sys.stderr)
        return 1
    finally:
        cleanup(adb)
    print("RÉUSSI : l'écoute du mot d'activation reprend réellement après le redémarrage.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
