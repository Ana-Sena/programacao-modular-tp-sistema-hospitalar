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

    def test_rotas_hospitalares_sao_encaminhadas_sem_abrir_servidor(self):
        rotas = [('POST', '/pacientes'), ('POST', '/profissionais'), ('POST', '/quartos'),
                 ('POST', '/internacoes'), ('PATCH', '/internacoes/i1/situacao'),
                 ('GET', '/quartos/indicadores'), ('GET', '/quartos/disponiveis'),
                 ('POST', '/salas-cirurgicas'), ('GET', '/salas-cirurgicas'),
                 ('POST', '/procedimentos-cirurgicos'), ('GET', '/procedimentos-cirurgicos/1'),
                 ('PATCH', '/procedimentos-cirurgicos/1/situacao'),
                 ('GET', '/atendimentos?modalidade=CIRURGIA&situacao=AGENDADO'),
                 ('GET', '/atendimentos/indicadores/por-profissional'),
                 ('GET', '/atendimentos/indicadores/por-modalidade')]
        for metodo, rota in rotas:
            with self.subTest(metodo=metodo, rota=rota):
                handler = self.handler()
                handler.path = '/api' + rota
                handler.command = metodo
                resposta = HTTPError('http://localhost', 200, 'OK', {'Content-Type': 'application/json'}, io.BytesIO(b'[]'))
                with patch.object(dev, 'urlopen', return_value=resposta) as transporte:
                    handler.encaminhar()
                pedido = transporte.call_args.args[0]
                self.assertEqual(pedido.method, metodo)
                self.assertTrue(pedido.full_url.endswith(rota))
                self.assertEqual(handler.resultado, 200)

    def test_nao_encaminha_rotas_ou_operacoes_fora_do_escopo(self):
        for metodo, rota in [('POST', '/atendimentos'), ('GET', '/actuator'), ('DELETE', '/pacientes/p1')]:
            handler = self.handler()
            handler.path, handler.command = '/api' + rota, metodo
            handler.send_error = lambda codigo: setattr(handler, 'resultado', codigo)
            with patch.object(dev, 'urlopen') as transporte:
                handler.encaminhar()
                transporte.assert_not_called()
            self.assertEqual(handler.resultado, 404)

    def test_porta_frontend_configuravel_e_validada(self):
        with patch.dict(dev.os.environ, {'MEDCARE_FRONTEND_PORT': '5511'}):
            self.assertEqual(dev.porta_frontend(), 5511)
        for valor in ['0', '65536', 'abc']:
            with patch.dict(dev.os.environ, {'MEDCARE_FRONTEND_PORT': valor}):
                with self.assertRaises(SystemExit):
                    dev.porta_frontend()


if __name__ == '__main__':
    unittest.main()
