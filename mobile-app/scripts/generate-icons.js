/**
 * Regenerates every raster brand asset in assets/ from one vector source of truth.
 * Run after changing the mark's shape or colours: `node scripts/generate-icons.js`.
 * Requires `sharp` (devDependency) — not needed at runtime, only for asset generation.
 *
 * Same seed shape as web-app/src/components/common/Logo.jsx and web-app/public/favicon.svg —
 * keep the three in sync if the mark ever changes (web draws it as live SVG so it never needs
 * regenerating; only these raster exports do, because native app icons/splash must be PNGs).
 */
const sharp = require("sharp");
const path = require("path");

const GREEN = "#6E9B4E";
const CREAM = "#F6FAF1";
const DARK_GREEN = "#3D5A28";

// Compass needle + coin mark, drawn on a 1024x1024 canvas, centered at (512,512).
// Kept within a ~338px-radius safe circle (Android adaptive icon's 66% safe zone)
// so it survives circle/squircle/rounded-square masking on any launcher.
function markSvg({ transparent, monochrome }) {
  const bg = transparent ? "" : `<rect width="1024" height="1024" fill="${GREEN}"/>`;
  const needleTop = monochrome ? "#FFFFFF" : CREAM;
  const needleBottom = monochrome ? "#FFFFFF" : DARK_GREEN;
  const needleBottomOpacity = monochrome ? 0.55 : 1;
  const ring = monochrome ? "#FFFFFF" : CREAM;
  const dot = monochrome ? "#FFFFFF" : CREAM;
  const coinFill = monochrome ? "#FFFFFF" : CREAM;
  const coinStroke = monochrome ? "none" : GREEN;
  const coinText = monochrome ? "none" : GREEN;

  return `<svg width="1024" height="1024" viewBox="0 0 1024 1024" xmlns="http://www.w3.org/2000/svg">
${bg}
<circle cx="512" cy="460" r="220" fill="none" stroke="${ring}" stroke-width="32"/>
<path d="M512 300 L562 460 L512 590 Z" fill="${needleTop}"/>
<path d="M512 590 L462 460 L512 300 Z" fill="${needleBottom}" opacity="${needleBottomOpacity}"/>
<circle cx="512" cy="460" r="30" fill="${dot}"/>
<circle cx="660" cy="660" r="90" fill="${coinFill}" stroke="${coinStroke}" stroke-width="10"/>
${monochrome ? "" : `<text x="660" y="690" text-anchor="middle" font-size="90" font-weight="600" fill="${coinText}" font-family="Arial, sans-serif">đ</text>`}
</svg>`;
}

async function main() {
  const outDir = path.join(__dirname, "..", "assets");

  const jobs = [
    { name: "icon.png", svg: markSvg({ transparent: false, monochrome: false }), size: 1024 },
    { name: "android-icon-foreground.png", svg: markSvg({ transparent: true, monochrome: false }), size: 1024 },
    { name: "android-icon-monochrome.png", svg: markSvg({ transparent: true, monochrome: true }), size: 1024 },
    { name: "splash-icon.png", svg: markSvg({ transparent: true, monochrome: false }), size: 1024 },
    { name: "favicon.png", svg: markSvg({ transparent: false, monochrome: false }), size: 512 },
    { name: "logo.png", svg: markSvg({ transparent: true, monochrome: false }), size: 512 },
  ];

  for (const job of jobs) {
    const outPath = path.join(outDir, job.name);
    await sharp(Buffer.from(job.svg)).resize(job.size, job.size).png().toFile(outPath);
    console.log("wrote", outPath);
  }
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
