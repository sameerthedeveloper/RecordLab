import { Hanken_Grotesk, Newsreader, IBM_Plex_Mono } from "next/font/google";

/** The landing page's own faces (Almanac): grotesk heads, serif prose, mono for code and figures only. */
export const lpDisplay = Hanken_Grotesk({ subsets: ["latin"], weight: ["500", "600"], variable: "--lp-face-display", display: "swap" });
export const lpBody = Newsreader({ subsets: ["latin"], weight: ["400", "500"], style: ["normal", "italic"], variable: "--lp-face-body", display: "swap" });
export const lpMono = IBM_Plex_Mono({ subsets: ["latin"], weight: ["400", "500"], variable: "--lp-face-mono", display: "swap" });

export const lpFontVars = `${lpDisplay.variable} ${lpBody.variable} ${lpMono.variable}`;
