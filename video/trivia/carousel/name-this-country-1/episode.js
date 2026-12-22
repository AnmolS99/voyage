const INK = "#33261a", CREAM = "#fff6e8";

export default {
  answer: { name: "Ethiopia", art: "church", avoid: ["Ethiop", "Abyssinia", "Lalibela", "Bikila", "Kaldi", "Addis", "Amhar", "Kaffa"] },
  cover: { bg: "#d98c59", fg: INK, title: "Can you name this country?", more: "5 clues. Each one gets easier." },
  clues: [
    { bg: "#fac775", fg: INK, art: "calendar_", title: "A year here has 13 months", more: "Twelve have 30 days. The last has five, or six in a leap year.", short: "13 months in a year", crop: [513, 800, 640] },
    { bg: "#2a6173", fg: CREAM, art: "clock", title: "Sunrise is 12 o’clock", more: "The local clock starts with the daylight, so noon is 6.", short: "Sunrise is 12 o’clock", crop: [430, 790, 820] },
    { bg: "#f5c4b3", fg: INK, art: "medal", title: "Olympic gold, won barefoot", more: "Its runner took the 1960 marathon in Rome, in world record time.", short: "A barefoot Olympic gold", crop: [655, 830, 580] },
    { bg: "#34be82", fg: INK, art: "church", title: "Churches carved downwards", more: "Eleven of them, cut from solid rock around 800 years ago.", short: "Churches carved downwards", crop: [540, 874, 780] },
    { bg: "#8066cc", fg: CREAM, art: "coffee", title: "Arabica coffee still grows wild here", more: "Legend says a goatherd found it when his goats got lively.", short: "Wild arabica coffee", crop: [400, 720, 420], shade: true },
  ],
  recap: { bg: "#faf5ed", fg: INK, title: "Got it yet?" },
  end: { bg: "#1a2640", fg: CREAM, title: "What’s your guess?", more: "Comment the country and the clue that gave it away.", follow: "Follow <b>@myvoyage.app</b> for geography trivia" },
};
