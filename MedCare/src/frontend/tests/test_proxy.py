import importlib.util
import io
from pathlib import Path
import unittest
from unittest.mock import patch
from urllib.error import HTTPError, URLError

spec = importlib.util.spec_from_file_location('medcare_dev', Path(__file__).parents[1] / 'dev.py')
dev = importlib.util.module_from_spec(spec)
spec.loader.exec_module(dev)


class ProxyTest(unittest.TestCase):
    def handler(self):
        handler = object.__new__(dev.Handler)
        handler.path = '/api/consultas/c1/situacao'
        handler.command = 'PATCH'
        body = b'{"situacao":"CONFIRMADA"}'
        handler.headers = {'Content-Length': str(len(body))}
        handler.rfile = io.BytesIO(body)
        handler.wfile = io.BytesIO()
        handler.send_response = lambda status: setattr(handler, 'resultado', status)
        handler.send_header = lambda *args: None
        handler.end_headers = lambda: None
        return handler

    def test_preserva_patch_status_e_mensagem_de_conflito(self):
        handler = self.handler()
        corpo = b'{"mensagem":"Conflito de horario"}'
        erro = HTTPError('http://localhost', 409, 'Conflict', {'Content-Type': 'application/json'}, io.BytesIO(corpo))
        with patch.object(dev, 'urlopen', side_effect=erro) as transporte:
            handler.encaminhar()
        self.assertEqual(handler.resultado, 409)
        self.assertEqual(handler.wfile.getvalue(), corpo)
        pedido = transporte.call_args.args[0]
        self.assertEqual(pedido.method, 'PATCH')
        self.assertEqual(pedido.data, b'{"situacao":"CONFIRMADA"}')
        self.assertTrue(pedido.full_url.endswith('/consultas/c1/situacao'))

    def test_backend_indisponivel_retorna_502_em_json(self):
        handler = self.handler()
        with patch.object(dev, 'urlopen', side_effect=URLError('offline')):
            handler.encaminhar()
        self.assertEqual(handler.resultado, 502)
        self.assertIn(b'Backend indispon', handler.wfile.getvalue())


if __name__ == '__main__':
    unittest.main()
