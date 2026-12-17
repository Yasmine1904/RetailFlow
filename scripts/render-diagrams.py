"""Pinned PlantUML and C4 sources. No IDE plugin or Graphviz installation required."""
from pathlib import Path
import re
import subprocess
import sys
import urllib.request

ROOT=Path(__file__).resolve().parents[1]
TOOLS=ROOT/'.local/diagram-tools'
VERSION='1.2026.10'
C4_VERSION='v2.14.0'
IMAGE=f'plantuml/plantuml:{VERSION}'


def download(url,path):
    if not path.exists():
        with urllib.request.urlopen(url,timeout=30) as response: data=response.read()
        path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)


def main():
    sources=[ROOT/'docs/diagrams'/f'{name}.puml' for name in sys.argv[1:]] if len(sys.argv)>1 else sorted((ROOT/'docs/diagrams').glob('*.puml'))
    if not sources or any(not source.is_file() or source.parent != ROOT/'docs/diagrams' for source in sources):
        raise SystemExit('Pass diagram basenames from docs/diagrams, without extensions.')
    c4=TOOLS/f'c4-{C4_VERSION}'
    for name in ['C4','C4_Context','C4_Container','C4_Component','C4_Deployment']:
        download(f'https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/{C4_VERSION}/{name}.puml',c4/f'{name}.puml')
    # C4 2.14.0 retains three legacy preprocessor globals. Modern PlantUML warns
    # visibly unless their declarations and references use the $ identifier prefix.
    # This deterministic, idempotent spelling change preserves the macro semantics.
    for library in c4.glob('*.puml'):
        original=library.read_text(encoding='utf-8')
        patched=re.sub(r'(?<![\w$])(NEW_C4_STYLE|ROUNDED_STYLE|NO_LAY_ROTATE)\b',r'$\1',original)
        if original!=patched:library.write_text(patched,encoding='utf-8',newline='\n')
    # Mount only diagram inputs/output and the pinned library, never .env or signing material.
    subprocess.run(['docker','run','--rm','--label','app=retailflow','--network','none','--memory','512m',
                    '--mount',f'type=bind,source={ROOT / "docs/diagrams"},target=/work/docs/diagrams',
                    '--mount',f'type=bind,source={c4},target=/work/.local/diagram-tools/c4-{C4_VERSION},readonly',
                    '--workdir','/work',IMAGE,'-failfast2','-tsvg',*[f'/work/docs/diagrams/{source.name}' for source in sources]],cwd=ROOT,check=True,timeout=300)
    for source in sources:
        svg=source.with_suffix('.svg')
        if not svg.exists() or 'Syntax Error' in svg.read_text(encoding='utf-8'):raise RuntimeError(f'Invalid render: {source.name}')
    print(f'Rendered {len(sources)} diagrams using pinned PlantUML/Graphviz and C4-PlantUML; inspect SVGs before publication.')


if __name__=='__main__':main()
