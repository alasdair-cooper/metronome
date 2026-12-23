"""Regenerate the shared tempo font from the original Edwin Italic OTF."""

import sys
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont


def main(source: str) -> None:
    font = TTFont(source, recalcTimestamp=False)
    options = subset.Options()
    options.name_IDs = ["*"]
    options.layout_features = ["*"]
    subsetter = subset.Subsetter(options)
    subsetter.populate(
        unicodes=subset.parse_unicodes("U+0020-007E,U+00A0-024F,U+0300-036F,U+2000-206F")
    )
    subsetter.subset(font)

    # The OFL reserves Edwin. Keep attribution and license records, but rename
    # this derivative in both OpenType naming tables.
    family = "Metronome Tempo"
    full_name = f"{family} Italic"
    postscript_name = "MetronomeTempo-Italic"
    names = {1: family, 3: f"{postscript_name};0.54", 4: full_name, 6: postscript_name}
    for record in font["name"].names:
        if record.nameID in names:
            record.string = names[record.nameID]

    cff = font["CFF "].cff
    top = cff.topDictIndex[0]
    top.FamilyName = family
    top.FullName = full_name
    cff.fontNames[0] = postscript_name
    font.save(Path(__file__).parent / "app/src/main/res/font/metronome_tempo_italic.otf")


if __name__ == "__main__":
    main(sys.argv[1])
