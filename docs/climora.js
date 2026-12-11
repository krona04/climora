// The interactive parts of the Climora website: the weather picker, the Beaufort gauge, the thermometer and the
// before/after slider. Every number is worked out with the same formulas as the mod.
(() => {
  const data = (id) => {
    const node = document.getElementById(id);
    return node ? JSON.parse(node.textContent) : null;
  };
  const number = (value, digits = 0) => new Intl.NumberFormat(document.documentElement.lang, {
    minimumFractionDigits: digits, maximumFractionDigits: digits,
  }).format(value);
  const fill = (text, values) => text.replace(/\{(\w+)\}/g, (_, key) => values[key]);

  // --- Weather picker -------------------------------------------------------------------------------------------
  const weather = data("weather-data");
  if (weather) {
    const picker = document.querySelector(".viewer-picker");
    const image = document.getElementById("weather-image");
    const show = (key) => {
      const kind = weather.kinds[key];
      image.src = `${weather.base}${key}.webp`;
      // On the shader page the same moment with the pack lies over it, behind the slider.
      const after = document.getElementById("weather-after");
      if (after) after.src = `${weather.after}${key}.webp`;
      image.alt = kind.name;
      image.classList.remove("changed");
      void image.offsetWidth;
      image.classList.add("changed");
      document.getElementById("weather-name").textContent = kind.name;
      document.getElementById("weather-text").textContent = kind.text;
      document.getElementById("weather-why").textContent = kind.why;
      for (const button of picker.querySelectorAll("button")) {
        button.setAttribute("aria-pressed", String(button.dataset.kind === key));
      }
    };
    picker.addEventListener("click", (event) => {
      const button = event.target.closest("button[data-kind]");
      if (button) show(button.dataset.kind);
    });
    for (const key of Object.keys(weather.kinds)) {
      new Image().src = `${weather.base}${key}.webp`;
      if (weather.after) new Image().src = `${weather.after}${key}.webp`;
    }
    picker.hidden = false;
  }

  // --- Beaufort gauge -------------------------------------------------------------------------------------------
  // Climora: force = (v / 0.836)^(2/3); the weather vane gives round(force * 15 / 12); the wind tops out at 32 m/s.
  for (const gauge of document.querySelectorAll(".beaufort")) {
    const text = data(gauge.dataset.source);
    const slider = gauge.querySelector("input");
    const speedAt = (force) => 0.836 * Math.pow(Math.max(force, 0), 1.5);
    const update = () => {
      const force = Number(slider.value);
      const low = force === 0 ? 0 : speedAt(force - 0.5), high = Math.min(speedAt(force + 0.5), 32);
      const mid = speedAt(force);
      gauge.querySelector(".big").firstChild.textContent = number(force);
      const forms = text.unit, kind = new Intl.PluralRules(document.documentElement.lang).select(force);
      gauge.querySelector(".big small").textContent = forms.length < 3 ? forms[0] : forms[{ one: 0, few: 1 }[kind] ?? 2];
      gauge.querySelector(".name").textContent = text.names[force].charAt(0).toUpperCase() + text.names[force].slice(1);
      gauge.querySelector(".sub").textContent = force >= 12
        ? text.beyond
        : `${number(low, 1)}–${number(high, 1)} ${text.ms} · ${number(low * 3.6)}–${number(high * 3.6)} ${text.kmh}`;
      gauge.querySelector(".signal").textContent = fill(text.signal, { n: number(Math.round(force * 15 / 12)) });
      gauge.querySelector(".meter i").style.width = `${force / 12 * 100}%`;
      const drift = Math.round(Math.min(mid, 32) * 0.17 * 2) / 2;
      const list = gauge.querySelector(".gauge-effects");
      list.replaceChildren(...text.effects.map((effect) => {
        const item = document.createElement("li");
        const on = force >= effect.from;
        const full = effect.full !== undefined && force >= effect.full;
        item.className = on ? "on" : "";
        const icon = document.createElement("span");
        icon.textContent = effect.icon;
        const words = document.createElement("div");
        words.textContent = fill(on ? (full && effect.strong ? effect.strong : effect.text) : effect.off, { drift: number(drift, 1) });
        item.append(icon, words);
        return item;
      }));
    };
    slider.addEventListener("input", update);
    update();
  }

  // --- Thermometer ----------------------------------------------------------------------------------------------
  // T = mean - 0.03 °C per block above the biome's own height + swing * cos(time since 15:00), the swing cut by
  // 60 % under full cloud, and 3 °C less in full rain. Snow at 0 °C and below, rain from +2 °C, sleet between.
  for (const box of document.querySelectorAll(".thermo")) {
    const text = data(box.dataset.source);
    const [biome, height, time] = ["biome", "height", "time"].map((name) => box.querySelector(`[name="${name}"]`));
    const [cloud, rain] = ["cloud", "rain"].map((name) => box.querySelector(`[name="${name}"]`));
    biome.replaceChildren(...text.biomes.map((entry, index) => new Option(entry.name, index, false, entry.name === text.start)));
    const update = () => {
      const entry = text.biomes[Number(biome.value)];
      const y = Number(height.value), ticks = Number(time.value);
      const phase = (((ticks - 9000) % 24000) + 24000) % 24000 / 24000;
      const swing = entry.swing * Math.cos(phase * 2 * Math.PI) * (cloud.checked ? 0.4 : 1);
      const t = entry.mean - 0.03 * (y - entry.height) + swing - (rain.checked ? 3 : 0);
      const hours = (Math.floor(ticks / 1000) + 6) % 24, minutes = Math.floor((ticks % 1000) * 0.06);
      box.querySelector("output[for=height]").textContent = `Y ${y}`;
      box.querySelector("output[for=time]").textContent = `${String(hours).padStart(2, "0")}:${String(minutes).padStart(2, "0")}`;
      box.querySelector(".big").firstChild.textContent = `${t > 0 ? "+" : t < 0 ? "−" : ""}${number(Math.abs(t), 1)}`;
      box.querySelector(".name").textContent = t <= 0 ? text.snow : t < 2 ? text.sleet : text.rain;
      box.querySelector(".sub").textContent = fill(text.detail, {
        mean: number(entry.mean, 1), swing: number(entry.swing, 1), h: entry.height,
      });
      const melt = t > 1 ? text.melts : t < -1 ? text.freezes : text.between;
      box.querySelector(".melt").textContent = melt;
      box.querySelector(".thermo-scale i").style.left = `${Math.min(100, Math.max(0, (t + 35) / 85 * 100))}%`;
    };
    for (const input of [biome, height, time, cloud, rain]) input.addEventListener("input", update);
    update();
  }

  // --- Before and after -----------------------------------------------------------------------------------------
  for (const compare of document.querySelectorAll(".compare")) {
    const input = compare.querySelector("input");
    const move = () => compare.style.setProperty("--cut", `${input.value}%`);
    input.addEventListener("input", move);
    move();
  }
})();
