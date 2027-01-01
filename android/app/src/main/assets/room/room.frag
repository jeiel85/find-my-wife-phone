// 거실. 따로 구운 빛들을 실제 상태만큼 더하고, 소리를 방 안의 거리대로 퍼뜨린다.
in vec2 vAt;            // 0..1, 위가 0
out vec4 oColor;

uniform sampler2D uL0, uL1, uL2, uL3, uFill, uDepth;
uniform vec3 uT0, uT1, uT2, uT3;   // 빛마다의 색 × 세기
uniform float uFillGain;
uniform vec4 uCrop;                // 그림에서 보이는 자리: xy 크기, zw 왼쪽 위
uniform vec3 uEye, uRight, uUp, uFwd;
uniform vec2 uTan;                 // 가로·세로 반각의 탄젠트
uniform vec3 uSrc[2];              // 소리가 나는 자리: 벨, 숨은 폰
uniform vec3 uTone[2];             // 그 소리의 빛깔
uniform vec4 uWave[8];             // 반지름, 세기, 누구 소리인지, 꼬리 길이
uniform vec4 uVeil;                // 글자 뒤 어둠: 위 세기, 위 끝, 아래 세기, 아래 시작
uniform float uExpose;
uniform float uSeed;

vec3 light(sampler2D t, vec2 uv) { vec3 c = texture(t, uv).rgb; return c * c; }

vec3 curve(vec3 x) {
  x = max(x, 0.);
  x = clamp(x * (2.51 * x + .03) / (x * (2.43 * x + .59) + .14), 0., 1.);
  return pow(x, vec3(1. / 2.2));
}

float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }

void main() {
  vec2 uv = uCrop.zw + vAt * uCrop.xy;
  vec3 col = light(uL0, uv) * uT0 + light(uL1, uv) * uT1 + light(uL2, uv) * uT2;
  if (uT3.r + uT3.g + uT3.b > 0.) col += light(uL3, uv) * uT3;

  // 화소가 놓인 자리를 되살린다.
  vec2 s = (uv * 2. - 1.) * uTan;
  vec3 ray = normalize(uFwd + s.x * uRight - s.y * uUp);
  float far = texture(uDepth, uv).r;
  vec3 at = uEye + ray * far;
  vec3 skin = vec3(0.);
  bool lit = false;
  for (int i = 0; i < 8; i++) {
    vec4 w = uWave[i];
    if (w.y <= 0.) continue;
    int k = int(w.z + .5);
    vec3 src = uSrc[k];
    float d = distance(at, src), x = w.x - d;
    // 앞선 금 하나와, 지나간 자리에 잠깐 남는 빛.
    float fine = fwidth(d), line = max(.010, min(fine * 1.4, .05));
    float body = smoothstep(-line, line, x) * exp(-max(x, 0.) / w.w);
    // 물건의 윤곽에서는 거리가 뛴다. 거기에 금을 그으면 테두리처럼 보이므로 뺀다.
    float edge = exp(-x * x / (line * line * 2.2)) * (1. - smoothstep(.025, .07, fine));
    skin += uTone[k] * w.y * (body * .55 + edge * .95) / (1. + .10 * w.x * w.x);
    lit = true;
    // 공기 속의 둥근 막. 눈길이 막을 스치는 가장자리에서만 보인다.
    vec3 o = uEye - src;
    float along = -dot(o, ray), b = sqrt(max(dot(o, o) - along * along, 0.));
    float seen = smoothstep(-.05, .25, far - along) * step(0., along);
    float rim = (b - w.x) / (.006 + .010 * w.x);
    col += uTone[k] * w.y * seen * exp(-rim * rim) * .030 / (.35 + w.x);
  }
  if (lit) col += light(uFill, uv) * uFillGain * skin;

  // 글자가 놓이는 위아래는 방이 어두워지는 만큼만 누른다.
  float top = 1. - smoothstep(0., max(uVeil.y, .001), vAt.y), low = smoothstep(uVeil.w, 1., vAt.y);
  col *= (1. - uVeil.x * top) * (1. - uVeil.z * low);

  vec3 c = curve(col * uExpose);
  float n = hash(gl_FragCoord.xy + uSeed) + hash(gl_FragCoord.yx + uSeed + 17.) - 1.;
  oColor = vec4(c + n / 255., 1.);
}
