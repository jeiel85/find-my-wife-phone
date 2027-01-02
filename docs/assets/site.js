// 눌러 보는 견본. 실제 흐름(보냄, 거절할 수 있는 시간, 울림, 찾음)을 따르고 10초만 3초로 줄였다.
(() => {
  const $ = (id) => document.getElementById(id);
  const sides = $("sides"), bell = $("bell"), den = $("den");
  if (!sides || !bell) return;
  const rooms = [...document.querySelectorAll("[data-room]")], dens = [...document.querySelectorAll("[data-den]")];
  const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
  let state = "idle", timers = [];
  const later = (ms, fn) => timers.push(setTimeout(fn, ms));
  const stop = () => { timers.forEach(clearTimeout); timers = []; };

  // 좁은 화면에서는 이야기가 있는 쪽 폰으로 넘긴다.
  const look = (i) => {
    if (sides.scrollWidth <= sides.clientWidth + 4) return;
    const f = sides.children[i];
    sides.scrollTo({ left: f.offsetLeft - (sides.clientWidth - f.offsetWidth) / 2, behavior: calm ? "auto" : "smooth" });
  };
  const room = (name, title, detail, button, asButton) => {
    $("view").classList.toggle("ringing", name === "ringing");
    rooms.forEach((i) => i.classList.toggle("on", i.dataset.room === name));
    $("sayTitle").textContent = title;
    $("sayDetail").textContent = detail;
    bell.firstElementChild.textContent = button;
    bell.classList.toggle("stop", !!asButton);
  };
  const other = (name, title = "", detail = "", button = "") => {
    dens.forEach((i) => i.classList.toggle("on", i.dataset.den === name));
    den.classList.toggle("ringing", name === "ringing");
    den.classList.toggle("call", name === "call");
    $("denSay").hidden = !title;
    $("denTitle").textContent = title;
    $("denDetail").textContent = detail;
    $("denAct").hidden = !button;
    $("denBtn").textContent = button;
    $("denLeft").hidden = name !== "call";
  };

  const rest = (title, detail, face = "idle") => { stop(); state = "idle"; room(face, title, detail, "울리기"); other(""); look(0); };
  const ring = () => {
    state = "ringing";
    room("ringing", "엄마님 폰이 울리고 있어요", "소리를 따라가 보세요", "그만 울리기", true);
    other("ringing", "여기 있어요!", "아빠님이 찾고 있어요", "찾았어요");
  };
  const press = () => {
    stop();
    state = "sent";
    sides.classList.add("live");
    room("sent", "요청을 보냈어요", "엄마님 폰의 답을 기다리고 있어요", "그만", true);
    later(1100, () => {
      state = "confirm";
      room("confirm", "엄마님 폰에 요청이 떴어요", "견본이라 10초를 3초로 줄였어요", "그만", true);
      other("call", "아빠님이 폰을 찾고 있어요", "", "거절하기");
      look(1);
      [3, 2, 1].forEach((n, i) => later(i * 1000, () => { $("denCount").textContent = n; }));
      later(3000, ring);
    });
  };
  const found = () => {
    stop();
    state = "found";
    room("found", "찾았대요", "소리 설정은 원래대로 돌아갔어요", "다시 울리기");
    other("");
    look(0);
  };

  bell.addEventListener("click", () => {
    if (state === "idle" || state === "found") press();
    else rest("울림을 멈췄어요", "누르면 다시 울려요");
  });
  $("denBtn").addEventListener("click", () => {
    if (state === "ringing") found();
    else if (state === "confirm") rest("거절했어요", "엄마님 폰에서 ‘거절하기’를 눌렀어요", "sorry");
  });
})();
