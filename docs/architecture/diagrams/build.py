"""Build the architecture SVGs.

    python3 docs/architecture/diagrams/build.py            # every spec
    python3 docs/architecture/diagrams/build.py uc02 fn_   # specs whose name starts with these
    python3 docs/architecture/diagrams/build.py --png DIR  # also screenshot each SVG into DIR (needs Chrome)

Each file in specs/ builds a diagram named `d`; it is written to
docs/architecture/img/<spec name>.svg.
"""

import importlib.util
import pathlib
import re
import subprocess
import sys

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE.parent / "img"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
sys.dont_write_bytecode = True
sys.path.insert(0, str(HERE))


def main(argv):
    png = None
    if "--png" in argv:
        i = argv.index("--png")
        png = pathlib.Path(argv[i + 1])
        argv = argv[:i] + argv[i + 2:]
        png.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(exist_ok=True)
    for spec in sorted((HERE / "specs").glob("*.py")):
        if argv and not any(spec.stem.startswith(a) for a in argv):
            continue
        mod_spec = importlib.util.spec_from_file_location(spec.stem, spec)
        mod = importlib.util.module_from_spec(mod_spec)
        mod_spec.loader.exec_module(mod)
        svg = mod.d.render()
        target = OUT / f"{spec.stem}.svg"
        target.write_text(svg)
        line = f"{target.relative_to(HERE.parent)}"
        if png:
            w, h = re.search(r'width="(\d+)" height="(\d+)"', svg).groups()
            subprocess.run([CHROME, "--headless=new", "--hide-scrollbars", f"--screenshot={png / (spec.stem + '.png')}",
                            f"--window-size={w},{h}", target.as_uri()], capture_output=True)
            line += f"  ->  {png / (spec.stem + '.png')}"
        print(line)


if __name__ == "__main__":
    main(sys.argv[1:])
