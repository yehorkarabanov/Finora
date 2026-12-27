// What the page does by itself: it says who is asking, opens and closes what is on it, and talks to Telegram.
// Everything it shows comes from the server, see ../pages.py.
"use strict";
{
  // The button's address has the ticket behind the #, and Telegram adds what it knows about the person, signed.
  // It is read here and not from Telegram's script, so that the event opens also when that one can't be loaded.
  const launch = new URLSearchParams(location.hash.slice(1).replace("?", "&"));
  const signed = launch.get("tgWebAppData") ?? "";
  const read = (json) => { try { return JSON.parse(json) ?? {}; } catch { return {}; } };
  const language = read(new URLSearchParams(signed).get("user")).language_code;

  const telegram = () => (window.Telegram?.WebApp?.initData ? window.Telegram.WebApp : null);
  const open = () => [...document.querySelectorAll("dialog[open]")].at(-1);

  // Light or dark, as Telegram is: before the first paint, and when it changes.
  const paint = (dark) => {
    document.getElementById("light").media = dark ? "not all" : "all";
    document.documentElement.style.colorScheme = dark ? "dark" : "light";
  };
  const isDark = (colour) => {
    const [red, green, blue] = [1, 3, 5].map((at) => parseInt(colour.slice(at, at + 2), 16));
    return red * 0.299 + green * 0.587 + blue * 0.114 < 128;
  };
  const background = read(launch.get("tgWebAppThemeParams")).bg_color;
  if (background) paint(isDark(background));

  const meet = () => {
    const app = telegram();
    if (!app) return;
    const dress = () => {
      paint(app.colorScheme === "dark");
      const surface = getComputedStyle(document.documentElement).getPropertyValue("--surface").trim();
      app.setHeaderColor(surface);
      app.setBackgroundColor(surface);
    };
    dress();
    app.onEvent("themeChanged", dress);
    app.BackButton.onClick(() => open()?.close());
    app.disableVerticalSwipes();
    app.expand();
    app.ready();
  };
  document.addEventListener("DOMContentLoaded", () => {
    if (window.Telegram) meet();
    else document.getElementById("telegram").addEventListener("load", meet);
  });

  // Dialogs.
  const settle = () => {
    const app = telegram();
    if (!app) return;
    if (open()) app.BackButton.show();
    else {
      app.BackButton.hide();
      app.disableClosingConfirmation();
    }
  };
  const show = (dialog) => {
    if (dialog.open) return;
    dialog.style.removeProperty("--drag");
    dialog.showModal();
    settle();
    telegram()?.HapticFeedback.impactOccurred("light");
  };
  document.addEventListener("click", ({ target, detail }) => {
    // A finger on the handle is followed below; without one it is a button like the others.
    if (detail > 0 && target.closest(".grab")) return;
    const opener = target.closest("[data-opens]");
    if (opener) show(document.getElementById(opener.dataset.opens));
    // On the dialog itself is only a click beside what is in it.
    else if (target.closest("[data-closes]") || target.matches("dialog.sheet")) target.closest("dialog").close();
    else if (target.closest("[data-ends]")) telegram()?.close();
  });
  document.addEventListener("close", settle, true);

  // A sheet goes with the finger that pulls it by its handle.
  document.addEventListener("pointerdown", (start) => {
    const sheet = start.target.closest(".grab")?.closest("dialog");
    if (!sheet) return;
    const pulled = (event) => Math.max(0, event.clientY - start.clientY);
    const follow = (event) => sheet.style.setProperty("--drag", `${pulled(event)}px`);
    const release = (event) => {
      document.removeEventListener("pointermove", follow);
      const way = pulled(event);
      const isThrown = way > 96 || way / Math.max(1, event.timeStamp - start.timeStamp) > 0.5;
      if (event.type === "pointerup" && (way < 8 || isThrown)) sheet.close();
      else sheet.style.removeProperty("--drag");
    };
    document.addEventListener("pointermove", follow);
    for (const end of ["pointerup", "pointercancel"]) document.addEventListener(end, release, { once: true });
  });

  document.addEventListener("input", ({ target }) => {
    if (target.closest("dialog")) telegram()?.enableClosingConfirmation();
  });
  document.addEventListener("change", ({ target }) => {
    if (target.matches("[type=checkbox], [type=radio]")) telegram()?.HapticFeedback.selectionChanged();
  });

  // Asking the server.
  document.addEventListener("htmx:configRequest", ({ detail }) => {
    detail.headers["Authorization"] = `tma ${signed}`;
    detail.headers["X-Event-Ticket"] = launch.get("t") ?? "";
    if (language) detail.headers["Accept-Language"] = language;
  });
  document.addEventListener("htmx:confirm", (event) => {
    const { question, issueRequest } = event.detail;
    if (!question || !telegram()?.isVersionAtLeast("6.2")) return;
    event.preventDefault();
    telegram().showConfirm(question, (yes) => yes && issueRequest(true));
  });

  // What went wrong is said where it was asked: in the form, or in place of the page while there is nothing on it.
  const complain = (asked, html) => {
    telegram()?.HapticFeedback.notificationOccurred("error");
    const place = asked.closest("form")?.querySelector(".wrong");
    if (place) place.innerHTML = html;
    else if (document.querySelector("main > .waiting, main > .problem")) document.getElementById("event").innerHTML = html;
    else {
      const note = document.createElement("div");
      note.className = "toast";
      note.innerHTML = html;
      (open() ?? document.getElementById("event")).append(note);
    }
    htmx.process(document.getElementById("event"));
  };
  const failed = () => document.getElementById("failed").innerHTML;
  document.addEventListener("htmx:beforeSwap", ({ detail }) => {
    if (detail.xhr.status < 400) return;
    detail.shouldSwap = false;
    const isPage = detail.xhr.getResponseHeader("Content-Type")?.startsWith("text/html");
    complain(detail.requestConfig.elt, isPage ? detail.xhr.responseText : failed());
  });
  for (const kind of ["htmx:sendError", "htmx:timeout"]) {
    document.addEventListener(kind, ({ detail }) => complain(detail.requestConfig.elt, failed()));
  }
  document.addEventListener("htmx:afterSwap", ({ detail }) => {
    const { target, xhr, requestConfig } = detail;
    document.documentElement.lang = xhr.getResponseHeader("Content-Language");
    // The server doesn't know in which part of the world it is evening already.
    const day = new Intl.DateTimeFormat(document.documentElement.lang, { day: "numeric", month: "short" });
    for (const time of target.querySelectorAll("time")) time.textContent = day.format(new Date(time.dateTime));
    const dialog = target.closest("dialog");
    if (dialog && target.tagName !== "OUTPUT") show(dialog);
    else if (requestConfig.verb !== "get" && target.id === "event") telegram()?.HapticFeedback.notificationOccurred("success");
    settle();
  });

  // Others add things too: whoever comes back to the page sees them.
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "visible" && !open()) document.dispatchEvent(new Event("seen-again"));
  });
}
