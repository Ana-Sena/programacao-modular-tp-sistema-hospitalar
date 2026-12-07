"""Servidor local estático com proxy restrito. Não usado em produção."""
import json
import os
import re
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
from urllib.request import Request, urlopen

API_URL = os.environ.get('MEDCARE_API_URL', 'http://127.0.0.1:8080').rstrip('/')


class Handler(SimpleHTTPRequestHandler):
    def encaminhar(self):
        rota = self.path.removeprefix('/api')
        caminho = urlsplit(rota).path
        rotas = {
            'GET': r'/(consultas(?:/[^/]+(?:/[^/]+)?)?|pacientes(?:/[^/]+)?|profissionais|quartos(?:/[^/]+)?|internacoes(?:/[^/]+)?|salas-cirurgicas|procedimentos-cirurgicos(?:/[^/]+)?|atendimentos(?:/indicadores/(?:por-profissional|por-modalidade))?)',
            'POST': r'/(consultas|pacientes|profissionais|quartos|internacoes|salas-cirurgicas|procedimentos-cirurgicos)',
            'PATCH': r'/(consultas|internacoes|procedimentos-cirurgicos)/[^/]+/situacao',
        }
        if not re.fullmatch(rotas.get(self.command, r'(?!)'), caminho):
            self.send_error(404)
            return
        tamanho = int(self.headers.get('Content-Length', 0))
        dados = self.rfile.read(tamanho) if tamanho else None
        pedido = Request(API_URL + rota, data=dados, method=self.command,
                         headers={'Content-Type': 'application/json', 'Accept': 'application/json'})
        try:
            resposta = urlopen(pedido, timeout=12)
        except HTTPError as erro:
            resposta = erro  # Preserva status e mensagem JSON de validação do backend.
        except (URLError, TimeoutError):
            corpo = json.dumps({'mensagem': 'Backend indisponível. Confira a API configurada no proxy.'}).encode()
            self.send_response(502)
            self.send_header('Content-Type', 'application/json; charset=utf-8')
            self.send_header('Content-Length', str(len(corpo)))
            self.end_headers()
            self.wfile.write(corpo)
            return
        with resposta:
            corpo = resposta.read()
            self.send_response(resposta.status)
            self.send_header('Content-Type', resposta.headers.get('Content-Type', 'application/json'))
            self.send_header('Content-Length', str(len(corpo)))
            self.end_headers()
            self.wfile.write(corpo)

    def do_GET(self):
        if self.path.startswith('/api/'):
            self.encaminhar()
        else:
            super().do_GET()

    def do_POST(self):
        if self.path.startswith('/api/'):
            self.encaminhar()
        else:
            self.send_error(404)

    do_PATCH = do_POST


def porta_frontend():
    try:
        porta = int(os.environ.get('MEDCARE_FRONTEND_PORT', '5500'))
        if not 1 <= porta <= 65535:
            raise ValueError()
        return porta
    except ValueError:
        raise SystemExit('MEDCARE_FRONTEND_PORT deve ser um inteiro entre 1 e 65535.')


if __name__ == '__main__':
    destino = urlsplit(API_URL)
    if destino.scheme != 'http' or destino.hostname not in ('localhost', '127.0.0.1', '::1') or destino.path or destino.query or destino.fragment:
        raise SystemExit('MEDCARE_API_URL deve apontar para uma origem HTTP local, sem caminho.')
    handler = partial(Handler, directory=str(Path(__file__).resolve().parent))
    porta = porta_frontend()
    print(f'Frontend: http://127.0.0.1:{porta}/assents/templates/index.html#consultas')
    ThreadingHTTPServer(('127.0.0.1', porta), handler).serve_forever()
