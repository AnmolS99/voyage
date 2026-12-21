function normalize(line) {
  return (
    line
      .normalize("NFKC")
      .toLowerCase()
      .replace(/(\d),(?=\d{3}\b)/g, "$1")
      .replace(/['’]s\b/g, "")
      .match(/[\p{L}\p{N}]+(?:\.\d+)?/gu) ?? []
  );
}

export function checkText(lines, frame) {
  const groups = lines.map(normalize);
  for (let i = 0; i < groups.length; i++) {
    for (let j = 0; j < i; j++) {
      const [short, long] =
        groups[i].length < groups[j].length
          ? [groups[i], groups[j]]
          : [groups[j], groups[i]];
      if (!short.length) continue;
      const phrase = long.some((_, start) =>
        short.every((word, k) => word === long[start + k]),
      );
      const number = short.some(
        (word) => /^\d/.test(word) && long.includes(word),
      );
      if (phrase || number) {
        throw Error(
          `Overlapping text at frame ${frame}: "${lines[j]}" and "${lines[i]}"`,
        );
      }
    }
  }
}
