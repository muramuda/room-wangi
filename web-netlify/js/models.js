export const ALL_GAMES = "Semua Game Online";
export const TIERS = ["Warrior", "Elite", "Master", "Grandmaster", "Epic+"];
export const GENRES = ["MOBA Online", "Shooter Online", "Battle Royale Online", "Strategy/RPG Online"];
export const COMPARE_LABEL = { lower: "Di bawah Anda", equal: "Setara", higher: "Di atas Anda" };

export function tierForSkill(skill) {
  if (skill < 20) return "Warrior";
  if (skill < 40) return "Elite";
  if (skill < 60) return "Master";
  if (skill < 80) return "Grandmaster";
  return "Epic+";
}

export function compare(value, mine) {
  return value < mine ? "lower" : value === mine ? "equal" : "higher";
}

const o = (n, name, gameTitle, onlineGenre, isBot, level, skillScore, isNewPlayer = false, notes = "") => ({
  id: "s" + String(n).padStart(2, "0"),
  name, gameTitle, onlineGenre, isBot, level, skillScore, isNewPlayer,
  tier: tierForSkill(skillScore),
  notes,
  createdAt: 1700000000000 + n
});

export const SAMPLE_OPPONENTS = [
  o(1, "Bot Rookie", "Mobile Legends", "MOBA Online", true, 10, 15),
  o(2, "Bot Standar", "Mobile Legends", "MOBA Online", true, 30, 40),
  o(3, "NoobMaster69", "Mobile Legends", "MOBA Online", false, 12, 18, true),
  o(4, "RajaLane", "Mobile Legends", "MOBA Online", false, 55, 78),
  o(5, "Bot Latihan", "PUBG Mobile", "Battle Royale Online", true, 12, 20),
  o(6, "SniperPro", "PUBG Mobile", "Battle Royale Online", false, 60, 85),
  o(7, "Pemula_Baru", "PUBG Mobile", "Battle Royale Online", false, 5, 10, true),
  o(8, "Bot Sedang", "Free Fire", "Battle Royale Online", true, 35, 45),
  o(9, "FF_Santai", "Free Fire", "Battle Royale Online", false, 25, 35),
  o(10, "Bot Recruit", "Call of Duty Mobile", "Shooter Online", true, 8, 14),
  o(11, "HeadshotKing", "Call of Duty Mobile", "Shooter Online", false, 70, 92),
  o(12, "Bot Kartu", "Clash Royale", "Strategy/RPG Online", true, 6, 20),
  o(13, "DeckNewbie", "Clash Royale", "Strategy/RPG Online", false, 4, 12, true),
  o(14, "Bot Penjelajah", "Genshin Impact", "Strategy/RPG Online", true, 15, 25),
  o(15, "Veteran RPG", "Genshin Impact", "Strategy/RPG Online", false, 58, 66)
];

/** Kandidat sesuai filter; bot lebih dulu, lalu skill terendah. */
export function filterOpponents(opps, f, me) {
  return opps
    .filter((x) =>
      (f.game === ALL_GAMES || x.gameTitle === f.game) &&
      (!f.onlyBots || x.isBot) &&
      (!f.skillBelow || x.skillScore < me.skill) &&
      (!f.levelBelow || x.level < me.level) &&
      (!f.newOnly || x.isNewPlayer) &&
      x.level <= f.maxLevel &&
      (f.tiers.size === 0 || f.tiers.has(x.tier)))
    .sort((a, b) => Number(b.isBot) - Number(a.isBot) || a.skillScore - b.skillScore);
}

/** Skill harus di bawah pemain, dan (bot ATAU level di bawah pemain).
 *  Prioritas: bot, pemain baru main, lalu skill terendah. */
export function pickBest(opps, f, me) {
  return opps
    .filter((x) =>
      (f.game === ALL_GAMES || x.gameTitle === f.game) &&
      x.level <= f.maxLevel &&
      x.skillScore < me.skill &&
      (x.isBot || x.level < me.level))
    .sort((a, b) =>
      Number(b.isBot) - Number(a.isBot) ||
      Number(b.isNewPlayer) - Number(a.isNewPlayer) ||
      a.skillScore - b.skillScore)[0] || null;
}
