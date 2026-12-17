"""Render the tutorial's three explicit A4 pages with readable text and code blocks."""
from pathlib import Path
import html
import re
import sys

ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'.local/doc-tools'))
try:
    from reportlab.lib import colors
    from reportlab.lib.pagesizes import A4
    from reportlab.lib.styles import ParagraphStyle
    from reportlab.pdfbase.pdfmetrics import stringWidth
    from reportlab.platypus import SimpleDocTemplate,Paragraph,Preformatted,Table,PageBreak
    from pypdf import PdfReader
except ImportError as error:
    raise SystemExit('Install document tools: python -m pip install --target .local/doc-tools -r scripts/requirements-docs.txt') from error

BODY=ParagraphStyle('Body',fontName='Helvetica',fontSize=10.3,leading=14,spaceAfter=8,textColor=colors.HexColor('#203c30'))
TITLE=ParagraphStyle('Title',parent=BODY,fontName='Helvetica-Bold',fontSize=15,leading=19,spaceAfter=12)
HEADING=ParagraphStyle('Heading',parent=BODY,fontName='Helvetica-Bold',fontSize=11.5,leading=15,spaceBefore=6,spaceAfter=8)
CODE=ParagraphStyle('Code',fontName='Courier',fontSize=8.3,leading=11.3,backColor=colors.HexColor('#f2f6f3'),
                    borderColor=colors.HexColor('#dce6df'),borderWidth=0.5,borderPadding=8,spaceBefore=4,spaceAfter=12)


def inline(text):
    parts=re.split(r'(`[^`]+`)',text)
    return ''.join(f'<font name="Courier" size="8.5">{html.escape(part[1:-1])}</font>' if part.startswith('`') else html.escape(part) for part in parts)


def blocks(source):
    result=[];paragraph=[];code=None
    def flush():
        if paragraph:result.append(Paragraph(inline(' '.join(paragraph)),BODY));paragraph.clear()
    for line in source.strip().splitlines():
        if line.startswith('```'):
            flush()
            if code is None:code=[]
            else:
                if any(stringWidth(item,'Courier',8.3)>A4[0]-100 for item in code):raise ValueError('Code block is wider than the page')
                result.append(Table([[Preformatted('\n'.join(code),CODE)]],colWidths=[A4[0]-84],spaceBefore=4,spaceAfter=12,
                                    style=[('BACKGROUND',(0,0),(-1,-1),colors.HexColor('#f2f6f3')),
                                           ('BOX',(0,0),(-1,-1),0.5,colors.HexColor('#dce6df')),
                                           ('LEFTPADDING',(0,0),(-1,-1),8),('RIGHTPADDING',(0,0),(-1,-1),8),
                                           ('TOPPADDING',(0,0),(-1,-1),6),('BOTTOMPADDING',(0,0),(-1,-1),6)]));code=None
        elif code is not None:code.append(line)
        elif line.startswith('#'):
            flush();result.append(Paragraph(inline(line.lstrip('#').strip()),TITLE if line.startswith('# ') else HEADING))
        elif not line.strip():flush()
        else:paragraph.append(line.strip())
    flush()
    return result


def footer(canvas,document):
    canvas.saveState();canvas.setFillColor(colors.HexColor('#617568'));canvas.setFont('Helvetica',8)
    canvas.drawString(42,23,'RetailFlow | RabbitMQ tutorial')
    canvas.drawRightString(A4[0]-42,23,f'{document.page}/3');canvas.restoreState()


def render(source,destination):
    pages=source.split('<!-- pagebreak -->')
    if len(pages)!=3:raise ValueError('Tutorial must contain three explicit pages')
    story=[]
    for index,page in enumerate(pages):
        if index:story.append(PageBreak())
        story.extend(blocks(page))
    SimpleDocTemplate(str(destination),pagesize=A4,leftMargin=42,rightMargin=42,topMargin=36,bottomMargin=40,
                      title='Asynchronous Communication Between Spring Boot Microservices Using RabbitMQ',author='').build(story,onFirstPage=footer,onLaterPages=footer)
    if len(PdfReader(destination).pages)!=3:raise ValueError('Tutorial overflow: shorten the text; three pages required')
    print('Rendered tutorial: 3 A4 pages; readable body text and shaded code blocks.')


if __name__=='__main__':
    directory=ROOT/'docs/tutorial'
    render((directory/'RabbitMQ-Tutorial.md').read_text(encoding='utf-8'),directory/'RabbitMQ-Tutorial.pdf')
