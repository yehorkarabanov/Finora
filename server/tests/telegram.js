// Stands in for Telegram's own script: the same names, and it writes down what it is asked for.
"use strict";
{
  const asked = (window.asked = []);
  const note = (name) => (...values) => { asked.push([name, ...values.filter((value) => typeof value !== "function")].join(" ")); };
  const isLight = matchMedia("(prefers-color-scheme: light)").matches;
  window.Telegram = {
    WebApp: {
      initData: new URLSearchParams(location.hash.slice(1)).get("tgWebAppData") ?? "",
      colorScheme: isLight ? "light" : "dark",
      ready: note("ready"),
      expand: note("expand"),
      close: note("close"),
      onEvent: note("listen"),
      setHeaderColor: note("header"),
      setBackgroundColor: note("background"),
      disableVerticalSwipes: note("no swipes"),
      enableClosingConfirmation: note("guard"),
      disableClosingConfirmation: note("no guard"),
      isVersionAtLeast: () => true,
      showConfirm: (question, answer) => { asked.push(question); answer(true); },
      BackButton: { show: note("back"), hide: note("no back"), onClick: (go) => { window.goBack = go; } },
      HapticFeedback: { impactOccurred: note("impact"), notificationOccurred: note("notify"), selectionChanged: note("select") },
    },
  };
}
