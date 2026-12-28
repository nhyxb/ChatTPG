// Generated from singularity_switch.frag for AGSL RuntimeShader (API 33+).
package com.chatgpt.chattpg.ui.singularity

internal const val SINGULARITY_AGSL = """

        uniform float2 u_res;
        uniform float u_time;
        uniform float u_progress;
        uniform float u_darkness;
        uniform float u_hover;
        uniform float u_eclipseFlash;
        uniform float u_padScale;

        float hash21(float2 p) {
          p = fract(p * float2(123.34, 456.21));
          p += dot(p, p + 45.32);
          return fract(p.x * p.y);
        }
        float noise(float2 p) {
          float2 i = floor(p);
          float2 f = fract(p);
          f = f * f * (3.0 - 2.0 * f);
          return mix(
            mix(hash21(i), hash21(i + float2(1.0, 0.0)), f.x),
            mix(hash21(i + float2(0.0, 1.0)), hash21(i + float2(1.0, 1.0)), f.x),
            f.y
          );
        }
        float fbm(float2 p) {
          float v = 0.0;
          float a = 0.5;
          float2x2 rot = float2x2(0.8, 0.6, -0.6, 0.8);
          for (int i = 0; i < 4; i++) {
            v += a * noise(p);
            p = rot * p * 2.03 + float2(13.7, 7.3);
            a *= 0.5;
          }
          return v;
        }
        float sdCapsule(float2 p, float2 a, float2 b, float r) {
          float2 pa = p - a;
          float2 ba = b - a;
          float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.00001), 0.0, 1.0);
          return length(pa - ba * h) - r;
        }
        float3 aces(float3 x) {
          return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
        }

        half4 main(float2 fragCoord) {
          float2 fc = float2(fragCoord.x, u_res.y - fragCoord.y);
          float2 uv = fc / u_res;
          float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
          float edgeFade = smoothstep(0.0, 0.24, edgeDist);
          edgeFade = edgeFade * edgeFade;

          float scale = u_res.y * u_padScale;
          float2 p = (fc - 0.5 * u_res) / scale;

          float trackR = 0.48;
          float halfSpan = 0.62;
          float orbR = 0.382;
          float2 leftPos = float2(-halfSpan, 0.0);
          float2 rightPos = float2(halfSpan, 0.0);

          float prog = clamp(u_progress, -0.08, 1.08);
          float prog01 = clamp(u_progress, 0.0, 1.0);
          float dark = clamp(u_darkness, 0.0, 1.0);
          float corona = smoothstep(0.45, 1.0, prog01);
          float eclipse = smoothstep(0.42, 0.96, prog01);
          float whVis = 1.0 - smoothstep(0.88, 1.0, prog01);

          float2 bhPos = mix(leftPos, rightPos, prog);
          float2 whPos = rightPos;
          float bhR = orbR * (1.0 + u_hover * 0.028);

          // Gravitational lensing around Black Hole
          float2 toBH = p - bhPos;
          float dBH = length(toBH);
          float2 dirBH = toBH / max(dBH, 0.0001);
          float dragBridge = sin(prog01 * 3.14159);
          float lensPower = bhR * bhR * (0.04 + 0.28 * dragBridge + 0.18 * corona);
          float deflect = lensPower / (dBH * dBH + bhR * bhR * 0.46);
          float2 lensedP = bhPos + toBH * (1.0 - min(deflect, 0.55));

          // Sculpted recessed capsule track with transparent alpha outside its outer bevel + glow
          float capD = sdCapsule(lensedP, leftPos, rightPos, trackR);
          float trackMask = 1.0 - smoothstep(-0.015, 0.018, capD);

          // Track rim & interior sculpted shading
          float wallT = clamp(-capD / (trackR * 0.28), 0.0, 1.0);
          float innerShade = mix(0.76, 1.0, wallT * wallT * (3.0 - 2.0 * wallT));
          float topShadow = smoothstep(-0.35, 0.45, lensedP.y);
          float3 trackLightCol = float3(0.87, 0.85, 0.81) * innerShade * mix(1.04, 0.92, topShadow);
          float3 trackDarkCol  = float3(0.032, 0.038, 0.062) * innerShade;
          float3 trackCol = mix(trackLightCol, trackDarkCol, dark);

          // White Hole & Black Hole light bounce inside the track
          float dWHTrack = length(lensedP - whPos);
          float3 whBounce = mix(float3(1.25, 0.96, 0.58), float3(2.0, 0.72, 0.2), eclipse) *
                          exp(-dWHTrack * 1.65) * 0.52 * whVis;
          float3 bhBounce = mix(float3(1.4, 0.72, 0.32), float3(0.68, 0.48, 1.45), 0.42) *
                          exp(-dBH * 1.9) * 0.42 * dark * (0.2 + corona);
          trackCol += whBounce + bhBounce;

          // Subtle capsule border bevel
          float rimLine = exp(-pow(capD / 0.022, 2.0));
          float3 rimCol = mix(
            mix(float3(0.68, 0.65, 0.61), float3(1.0, 0.99, 0.96), smoothstep(0.3, -0.3, lensedP.y)),
            float3(0.24, 0.28, 0.42),
            dark
          );

          float3 col = trackCol * trackMask + rimCol * rimLine * 0.55;
          float alpha = clamp(trackMask + rimLine * 0.65, 0.0, 1.0);

          // --- White Hole (Right) ---
          float2 toWH = lensedP - whPos;
          float dWH = length(toWH);
          if (whVis > 0.005) {
            float whAngle = atan(toWH.y, toWH.x);
            float plasma = fbm(float2(whAngle * 2.5 + u_time * 0.2, log(max(dWH, 0.02) / orbR + 0.15) * 4.2 - u_time * 1.15));
            float outerGlow = exp(-max(dWH - orbR, 0.0) / (orbR * 0.36)) * edgeFade;
            float3 whOuter = mix(float3(1.45, 0.98, 0.42), float3(2.2, 0.65, 0.16), eclipse);
            col += whOuter * outerGlow * 0.48 * whVis * smoothstep(orbR * 0.95, orbR * 1.02, dWH);
            alpha = max(alpha, outerGlow * 0.55 * whVis);

            float whMask = 1.0 - smoothstep(orbR * 0.96, orbR * 1.02, dWH);
            if (whMask > 0.001) {
              float rN = clamp(dWH / orbR, 0.0, 1.0);
              float limb = pow(max(1.0 - rN * rN, 0.0), 0.5);
              float3 rimGold = mix(float3(1.38, 0.74, 0.24), float3(1.98, 1.42, 0.65), plasma);
              float3 hotCore = float3(2.8, 2.7, 2.45);
              float3 coreLight = mix(rimGold, hotCore, smoothstep(0.08, 0.88, limb * (0.82 + 0.24 * plasma)));
              float3 coreEclipse = mix(float3(1.8, 0.3, 0.06), float3(2.6, 1.2, 0.34), limb * (0.78 + 0.25 * plasma));
              col = mix(col, mix(coreLight, coreEclipse, eclipse), whMask * whVis);
              alpha = max(alpha, whMask * whVis);
            }
          }

          // --- Gargantua Relativistic Black Hole (Draggable) ---
          float bhAngle = atan(toBH.y, toBH.x);
          float tilt = -0.24;
          float ct = cos(tilt), st = sin(tilt);
          float2 diskP = float2(ct * toBH.x - st * toBH.y, st * toBH.x + ct * toBH.y);
          float2 squashed = float2(diskP.x * 0.62, diskP.y * 2.8);
          float dDisk = length(squashed);
          float diskAngle = atan(squashed.y, squashed.x);
          float swirl1 = fbm(float2(diskAngle * 3.0 + u_time * 1.4, dDisk / bhR * 6.0 - u_time * 0.9));
          float swirl2 = fbm(float2(bhAngle * 4.0 - u_time * 1.6, dBH / bhR * 6.5));
          float doppler = 0.72 + 0.42 * smoothstep(-1.0, 1.0, -diskP.x / max(bhR * 1.6, 0.0001));

          float diskBand = exp(-pow((dDisk - bhR * 1.15) / (bhR * 0.24), 2.0));
          float diskVis = (0.6 + corona * 0.55 + u_eclipseFlash * 0.9) * (0.52 + 0.68 * swirl1);
          float3 diskHot = mix(float3(1.65, 0.48, 0.12), float3(2.85, 2.2, 1.28), clamp(swirl1 * doppler, 0.0, 1.0));
          float3 diskCool = float3(0.62, 0.38, 1.62);
          float3 diskCol = mix(diskCool, diskHot, smoothstep(bhR * 1.62, bhR * 1.0, dDisk));

          float outsideBH = smoothstep(bhR * 0.95, bhR * 1.03, dBH);
          float diskContrib = diskBand * diskVis * doppler * outsideBH * edgeFade;
          col += diskCol * diskContrib * (0.68 + 0.48 * dark);
          alpha = max(alpha, clamp(diskContrib * 0.82, 0.0, 1.0));

          // Corona & Einstein Photon Ring (strictly faded before canvas border so zero rectangular seam)
          float photonRing = exp(-abs(dBH - bhR * 1.015) / (bhR * (0.046 + 0.024 * corona + 0.028 * u_eclipseFlash)));
          float innerCorona = exp(-max(dBH - bhR, 0.0) / (bhR * (0.20 + 0.20 * corona + 0.20 * u_eclipseFlash))) * outsideBH * edgeFade;
          float3 coronaCol = mix(
            float3(2.6, 2.34, 1.86),
            mix(float3(2.15, 0.8, 0.26), float3(0.74, 0.54, 1.68), smoothstep(bhR * 1.05, bhR * 1.52, dBH)),
            smoothstep(bhR * 1.0, bhR * 1.25, dBH)
          );
          float cBoost = mix(0.42, 1.26, corona) + u_eclipseFlash * 1.35;
          float cGlow = (photonRing * 0.88 + innerCorona * 0.38 * (0.7 + 0.5 * swirl2)) * cBoost;
          col += coronaCol * cGlow * (0.52 + 0.58 * dark);
          alpha = max(alpha, clamp(cGlow * 0.68, 0.0, 1.0) * edgeFade);

          // Pitch-black Event Horizon Silhouette
          float bhCoreMask = 1.0 - smoothstep(bhR * 0.96, bhR * 1.015, dBH);
          if (bhCoreMask > 0.001) {
            float edge = smoothstep(bhR * 0.58, bhR * 1.0, dBH);
            float3 bhCore = float3(0.003, 0.004, 0.008) + float3(0.03, 0.02, 0.055) * edge * swirl2;
            float rightFacing = smoothstep(0.18, 0.98, dirBH.x);
            bhCore += float3(1.85, 1.18, 0.52) * pow(edge, 2.5) * rightFacing * (1.0 - eclipse * 0.92) * 0.72;

            float frontArc = exp(-abs(diskP.y + bhR * 0.06) / (bhR * 0.065)) *
                             smoothstep(bhR * 1.04, bhR * 0.3, abs(diskP.x));
            float frontCore = exp(-abs(diskP.y + bhR * 0.06) / (bhR * 0.02)) *
                              smoothstep(bhR * 1.02, bhR * 0.25, abs(diskP.x));
            float frontVis = (0.64 + 0.52 * corona) * (0.55 + 0.55 * swirl1);
            bhCore += diskHot * frontArc * frontVis * 0.75 + float3(2.65, 2.3, 1.7) * frontCore * frontVis * 0.65;

            col = mix(col, bhCore, bhCoreMask);
            alpha = max(alpha, bhCoreMask);
          }

          // Razor-sharp photon hairline
          float hairline = exp(-pow((dBH - bhR * 1.005) / (bhR * 0.018), 2.0));
          col += float3(2.45, 2.18, 1.72) * hairline * (mix(0.45, 1.38, corona) + u_eclipseFlash * 1.4) * (0.62 + 0.48 * dark);
          alpha = max(alpha, hairline * 0.85);

          col = aces(col);
          col = pow(col, float3(1.0 / 2.2));
          float outAlpha = clamp(alpha, 0.0, 1.0);
          return half4(half3(col * outAlpha), half(outAlpha));
        }

"""
