#!/usr/bin/env python3
"""Construit le guide du synthé (PDF).

    python3 docs/guide-synthe/construire_guide.py

Il faut Python 3 et Firefox ; Ghostscript, s'il est là, allège le fichier. Le script écrit une page HTML à partir des
textes (textes/*.py), des mesures du mod (donnees/*.json, refaites par outils/exporter.sh), des plans (plans/*.json) et
des photos (images/*.jpg), puis la fait imprimer par un Firefox sans fenêtre, avec un profil temporaire, piloté par son
protocole Marionette.

    python3 docs/guide-synthe/construire_guide.py ch04   # un seul chapitre, pour relire, dans build/
"""
import base64
import html
import importlib
import json
import os
import re
import shutil
import socket
import subprocess
import sys
import tempfile
import time
from pathlib import Path

ICI = Path(__file__).resolve().parent
RACINE = ICI.parent.parent
sys.dont_write_bytecode = True
sys.path.insert(0, str(ICI))
import blocs  # noqa: E402


PDF = ICI.parent / 'SiliciumCraft-guide-du-synthe.pdf'

STYLE = """
@page { size: 210mm 297mm; margin: 0; }
* { box-sizing: border-box; font-variant-ligatures: none; }
html, body { margin: 0; padding: 0; background: #fff; color: #111; }
body { font: 9.6pt/1.38 "Noto Sans", "DejaVu Sans", sans-serif; }
.page { width: 210mm; height: 296.6mm; position: relative; overflow: hidden; page-break-after: always; }
.page:last-child { page-break-after: auto; }
.corps { position: absolute; left: 15mm; top: 13mm; width: 180mm; height: 265mm; display: flow-root; overflow: hidden; }
.pied { position: absolute; left: 15mm; right: 15mm; bottom: 7mm; border-top: .3mm solid #999; padding-top: 1.5mm;
        display: flex; justify-content: space-between; font-size: 8pt; color: #444; }
h1 { font-size: 18pt; margin: 0 0 4mm; padding-bottom: 2mm; border-bottom: 1mm solid #a8201a; line-height: 1.2; }
h2 { font-size: 12.5pt; margin: 4mm 0 2mm; color: #7d1812; }
h3 { font-size: 10.5pt; margin: 3mm 0 1.5mm; }
p { margin: 0 0 2mm; }
ul { margin: 0 0 2mm; padding-left: 5mm; }
ol { margin: 0 0 1mm; padding-left: 7mm; }
li { margin-bottom: .8mm; }
ol + table, ul + table, ol + p, ol + figure, ol + .duo, ol + .attention, ol + .astuce, ol + .pourquoi { margin-top: 2.5mm; }
code { font-family: "DejaVu Sans Mono", monospace; font-size: 8.6pt; background: #eee; padding: 0 .6mm; }
table { width: 100%; border-collapse: collapse; margin: 0 0 3mm; font-size: 8.4pt; line-height: 1.3; }
th { background: #2e3238; color: #fff; text-align: left; padding: 1mm 1.5mm; }
td { border: .2mm solid #aaa; padding: .8mm 1.5mm; vertical-align: top; }
tr:nth-child(odd) td { background: #f4f4f4; }
table.etroit { width: auto; min-width: 70%; }
table.blocs td.n, table.blocs th.n { text-align: right; width: 10mm; }
table.pannes td:first-child { width: 36%; }
table.pannes td:nth-child(2) { width: 27%; }
.msg { font-weight: bold; }
.calc { font-family: "DejaVu Sans Mono", monospace; font-size: 8pt; line-height: 1.55; background: #eef3f8; white-space: pre-wrap;
        border-left: 1.2mm solid #1d5fbf; padding: 2mm 3mm; margin: 0 0 3mm; }
.pourquoi { background: #fdf6e3; border: .3mm solid #d9b96a; border-radius: 1.5mm; padding: 2mm 3mm; margin: 0 0 3mm; }
.pourquoi p { margin: 1mm 0 0; }
.attention { border: .5mm solid #a8201a; border-radius: 1.5mm; padding: 2mm 3mm; margin: 1mm 0 3mm; background: #fdecea; }
.astuce { border: .3mm solid #7fb08f; border-radius: 1.5mm; padding: 2mm 3mm; margin: 1mm 0 3mm; background: #edf7f0; }
.note { font-size: 8.4pt; color: #333; }
table.composants { font-size: 8pt; }
table.composants td.n, table.composants th.n { width: 11mm; text-align: right; }
table.composants td:nth-child(2) { width: 40mm; }
figure.dessin svg, figure.courbes svg { display: inline-block; }
figure.dessin { margin: 1mm 0 3mm; }
svg.schema, svg.courbe, svg.facade { font-family: "Noto Sans", "DejaVu Sans", sans-serif; }
figure.courbes .duo { gap: 4mm; margin: 0; }
figure { margin: 0 0 3mm; text-align: center; }
figure img { max-width: 100%; max-height: 88mm; border: .3mm solid #888; }
figcaption { font-size: 8pt; color: #444; }
figure.ecran img { max-height: 55mm; }
.duo { display: flex; flex-wrap: wrap; gap: 3mm; justify-content: center; margin-bottom: 1mm; }
.duo figure { width: 86mm; margin: 0 0 2mm; }
.duo.ecrans img { max-height: 60mm; }
img { image-rendering: auto; }
svg.plan { display: block; margin: 0 auto 1mm; font-family: "DejaVu Sans", sans-serif; }
.couche h3 { margin-top: 1mm; }
.legende { display: flex; flex-wrap: wrap; gap: 1mm 4mm; font-size: 7.8pt; border: .2mm solid #bbb; padding: 1.5mm 2mm; margin: 1mm 0 3mm; }
.legende i { display: inline-block; width: 3.2mm; height: 3.2mm; margin-right: 1mm; vertical-align: middle; border: .2mm solid #333; }
.legende i.pointille { border: .25mm dashed #999; }
.flux { margin: 1mm 0 3mm; }
.flux .rang { display: flex; flex-wrap: wrap; align-items: center; justify-content: center; margin-bottom: 2mm; row-gap: 2mm; }
.boite { border: .3mm solid #333; border-radius: 1.2mm; padding: 1mm 1.8mm; font-size: 8pt; background: #fff; }
.boite.machine { background: #ffe7b8; font-weight: bold; }
.fleche { display: inline-flex; flex-direction: column; align-items: center; margin: 0 1mm; min-width: 5mm; }
.fleche small { font-size: 6.6pt; color: #333; line-height: 1.1; }
.fleche b { line-height: .9; }
.titre { font-size: 30pt; font-weight: bold; margin: 2mm 0 1mm; line-height: 1.15; }
.sous { font-size: 14pt; color: #444; margin-bottom: 6mm; }
.sommaire { margin-top: 5mm; }
.sommaire a { display: flex; color: #111; text-decoration: none; padding: 1.1mm 0; border-bottom: .2mm dotted #888; font-size: 11pt; }
.sommaire a span { flex: 1; }
"""

SCRIPT = """
window.addEventListener('load', async () => {
  await document.fonts.ready;
  const source = document.getElementById('source');
  const livre = document.getElementById('livre');
  let corps = null;
  const trop = () => corps.scrollHeight > corps.clientHeight + 1;
  function page() {
    const p = document.createElement('div');
    p.className = 'page';
    p.innerHTML = '<div class="corps"></div><div class="pied"><span>SiliciumCraft — guide du synthé</span><span class="num"></span></div>';
    livre.appendChild(p);
    corps = p.firstChild;
  }
  const debords = [];
  for (const chapitre of source.children) {
    page();
    // un bloc « colle » (titre) reste avec celui qui le suit
    let groupe = [];
    const blocs = Array.from(chapitre.children);
    // un paragraphe qui annonce la suite (« … : », ou seul entre un titre et un tableau) reste avec elle
    blocs.forEach((b, i) => {
      const suivant = blocs[i + 1];
      if (b.tagName !== 'P' || !suivant) return;
      const annonce = b.textContent.trim().endsWith(':');
      const seul = i > 0 && blocs[i - 1].classList.contains('colle') && suivant.tagName === 'TABLE';
      if (annonce || seul) b.classList.add('colle');
    });
    for (const bloc of blocs) {
      if (bloc.classList.contains('nouvelle-page') && corps.children.length) page();
      groupe.push(bloc);
      if (bloc.classList.contains('colle')) continue;
      groupe.forEach(b => corps.appendChild(b));
      if (trop()) {
        groupe.forEach(b => b.remove());
        if (corps.children.length) page();
        groupe.forEach(b => corps.appendChild(b));
        if (trop()) debords.push(bloc.textContent.slice(0, 60));
      }
      groupe = [];
    }
    groupe.forEach(b => corps.appendChild(b));
  }
  source.remove();
  const pages = Array.from(livre.children);
  pages.forEach((p, i) => p.querySelector('.num').textContent = 'page ' + (i + 1) + ' / ' + pages.length);
  pages.forEach((p, i) => p.querySelectorAll('h1[data-toc]').forEach(h => {
    const id = h.id;
    const ligne = document.querySelector('.sommaire a[href="#' + id + '"] b');
    if (ligne) ligne.textContent = i + 1;
  }));
  document.body.dataset.pret = pages.length + ' pages, blocs trop hauts : ' + JSON.stringify(debords);
  document.title = 'SiliciumCraft — Guide du synthé';
});
"""


def messages_connus():
    lang = json.loads((RACINE / 'src/generated/resources/assets/siliciumcraft/lang/fr_fr.json').read_text(encoding='utf-8'))
    return set(lang.values())


def modules(choix):
    """Les fichiers textes/chNN_*.py, dans l'ordre ; chacun a une fonction chapitre()."""
    fichiers = sorted((ICI / 'textes').glob('ch*.py'))
    return [importlib.import_module(f'textes.{f.stem}') for f in fichiers if not choix or f.stem.startswith(tuple(choix))]


UNITES = r'(?:[kMmµnpG]?(?:Ω|V|A|W|Hz|F|s|J)|dB|dB/octave|V/octave|octaves?|demi-tons?|cents?|ticks?|blocs?|min|°C)'


def typographie(corps):
    """Espaces insécables : devant : ; ? ! % », après «, et entre un nombre et son unité. Les balises ne bougent pas."""
    def texte(m):
        t = re.sub(r' ([:;?!%»])', '\u00a0\\1', m.group(0))
        t = t.replace('« ', '«\u00a0')
        return re.sub(r'(\d) (?=' + UNITES + r'(?![\w-]))', '\\1\u00a0', t)
    return re.sub(r'>[^<]+<', texte, corps)


def composer(choix=()):
    blocs.MESSAGES.clear()
    chapitres = [m.chapitre() for m in modules(choix)]
    inconnus = sorted(set(blocs.MESSAGES) - messages_connus())
    if inconnus:
        sys.exit('Messages absents de fr_fr.json : ' + ' | '.join(inconnus))
    for texte in re.findall(r'IMAGES/([\w-]+)\.jpg', json.dumps(chapitres)):
        if not (ICI / 'images' / f'{texte}.jpg').exists():
            print('image absente :', texte)
    for trou in re.findall(r'\[\[MESURE[^\]]*\]\]', json.dumps(chapitres, ensure_ascii=False)):
        print('à compléter :', trou)
    sommaire = []
    for i, chapitre in enumerate(chapitres):
        titre = re.sub('<[^>]+>', '', chapitre[0])
        chapitre[0] = chapitre[0].replace('<h1 ', f'<h1 id="c{i}" ', 1)
        sommaire.append(f'<a href="#c{i}"><span>{titre}</span><b>0</b></a>')
    couverture = ('<div class="titre">SiliciumCraft<br>Guide du synthé</div>'
                  '<div class="sous">Construire un synthé modulaire, module par module, et comprendre comment il marche<br>'
                  'Minecraft 1.21.1 · NeoForge</div>'
                  '<figure><img src="IMAGES/couverture.jpg"></figure>'
                  '<div class="sommaire">' + ''.join(sommaire) + '</div>')

    def aplatir(suite):
        for b in suite:
            if isinstance(b, list):
                yield from aplatir(b)
            else:
                yield b

    sources = [[f'<div>{couverture}</div>']] + chapitres
    corps = ''.join('<section>' + ''.join(aplatir(suite)) + '</section>' for suite in sources)
    corps = typographie(corps).replace('IMAGES/', (ICI / 'images').as_uri() + '/')
    return ('<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><title>SiliciumCraft — Guide du synthé</title>'
            f'<style>{STYLE}</style><script>{SCRIPT}</script></head><body>'
            f'<div id="livre"></div><div id="source">{corps}</div></body></html>')


class Marionette:
    def __init__(self, port):
        self.sock = socket.create_connection(('127.0.0.1', port), timeout=180)
        self.tampon = b''
        self.numero = 0
        self.lire()

    def lire(self):
        while b':' not in self.tampon:
            self.tampon += self.sock.recv(65536)
        taille, _, reste = self.tampon.partition(b':')
        taille = int(taille)
        while len(reste) < taille:
            morceau = self.sock.recv(1 << 20)
            if not morceau:
                raise ConnectionError('Firefox a fermé la connexion')
            reste += morceau
        self.tampon = reste[taille:]
        return json.loads(reste[:taille])

    def appeler(self, commande, arguments=None):
        self.numero += 1
        data = json.dumps([0, self.numero, commande, arguments or {}]).encode()
        self.sock.sendall(str(len(data)).encode() + b':' + data)
        _, _, erreur, resultat = self.lire()
        if erreur:
            raise RuntimeError(f'{commande} : {erreur}')
        return resultat


def imprimer(page_html):
    with tempfile.TemporaryDirectory(prefix='guide-', dir=ICI) as tmp:
        tmp = Path(tmp)
        profil = tmp / 'profil'
        profil.mkdir()
        (profil / 'user.js').write_text(
            'user_pref("marionette.port", 0);\n'
            'user_pref("datareporting.policy.dataSubmissionEnabled", false);\n'
            'user_pref("toolkit.telemetry.reportingpolicy.firstRun", false);\n'
            'user_pref("app.update.disabledForTesting", true);\n'
            'user_pref("network.proxy.type", 1);\n'          # aucun accès au réseau
            'user_pref("network.proxy.http", "127.0.0.1");\n'
            'user_pref("network.proxy.http_port", 9);\n'
            'user_pref("network.proxy.ssl", "127.0.0.1");\n'
            'user_pref("network.proxy.ssl_port", 9);\n')
        source = tmp / 'guide.html'
        source.write_text(page_html, encoding='utf-8')
        firefox = subprocess.Popen(['firefox', '--headless', '--no-remote', '--profile', str(profil), '--marionette'],
                                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                                   env={**os.environ, 'MOZ_CRASHREPORTER_DISABLE': '1'})
        try:
            port_file = profil / 'MarionetteActivePort'
            for _ in range(600):
                if port_file.exists() and port_file.read_text().strip():
                    break
                time.sleep(0.2)
            m = Marionette(int(port_file.read_text()))
            m.appeler('WebDriver:NewSession', {'capabilities': {}})
            m.appeler('WebDriver:Navigate', {'url': source.as_uri()})
            for _ in range(600):
                etat = m.appeler('WebDriver:ExecuteScript',
                                 {'script': 'return document.body.dataset.pret || ""', 'args': []})['value']
                if etat:
                    break
                time.sleep(0.2)
            else:
                raise RuntimeError('la mise en page ne s’est pas terminée')
            print('Mise en page :', etat)
            resultat = m.appeler('WebDriver:Print', {
                'page': {'width': 21.0, 'height': 29.7}, 'margin': {'top': 0, 'bottom': 0, 'left': 0, 'right': 0},
                'background': True, 'shrinkToFit': False})
            PDF.write_bytes(base64.b64decode(resultat['value']))
            try:
                m.appeler('Marionette:Quit')
            except (ConnectionError, OSError, RuntimeError):
                pass
        finally:
            try:
                firefox.wait(timeout=30)
            except subprocess.TimeoutExpired:
                firefox.kill()   # seulement le Firefox lancé ici
                firefox.wait()


def alleger():
    """Firefox range les photos sans perte ; Ghostscript les remet en JPEG, à la même définition."""
    if not shutil.which('gs'):
        return
    leger = PDF.with_suffix('.leger.pdf')
    subprocess.run(['gs', '-q', '-dNOPAUSE', '-dBATCH', '-dSAFER', '-sDEVICE=pdfwrite', '-dCompatibilityLevel=1.6',
                    '-dPDFSETTINGS=/printer', '-dPreserveAnnots=true', f'-sOutputFile={leger}', str(PDF)], check=True)
    leger.replace(PDF)


if __name__ == '__main__':
    if sys.argv[1:]:   # épreuve : quelques chapitres seulement, hors du dépôt
        PDF = RACINE / 'build' / ('epreuve-' + '-'.join(sys.argv[1:]) + '.pdf')
        PDF.parent.mkdir(exist_ok=True)
    imprimer(composer(sys.argv[1:]))
    alleger()
    print(f'{PDF.name} : {PDF.stat().st_size / 1e6:.1f} Mo')
