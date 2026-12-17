"""Deployment control-plane regression checks; runtime verification uses real Nuclio."""
import json
from pathlib import Path
import sys
import unittest
from unittest.mock import patch
from urllib.error import HTTPError

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import retailflow


class DeploymentTests(unittest.TestCase):
    def test_gateway_timeout_does_not_resubmit_or_accept_old_ready_source(self):
        def record(source):
            return {'status':{'state':'ready'},'spec':{'build':{'functionSourceCode':source}}}
        desired=record('NEW')
        states=iter([{'retailflow-csv':record('OLD')}, {'retailflow-csv':record('OLD')}, {'retailflow-csv':record('NEW')}])
        mutations=[]
        def response(url,method='GET',body=None,headers=None,timeout=15):
            self.assertEqual('false',headers['x-nuclio-wait-function-action'])
            if url.endswith('/api/projects'):return {}
            if method=='PUT':
                mutations.append(body)
                raise HTTPError(url,504,'Gateway timeout',None,None)
            return next(states)
        details=[{'NetworkSettings':{'Networks':{'retailflow':{}},'Ports':{}}}]
        with patch.object(retailflow,'function_config',return_value=desired), \
             patch.object(retailflow,'wait_http'), patch.object(retailflow,'http',side_effect=response), \
             patch.object(retailflow,'run',return_value=json.dumps(details)), \
             patch.object(retailflow,'compose') as invoke, patch.object(retailflow.time,'sleep') as sleep:
            retailflow.deploy_function()
        self.assertEqual([desired],mutations)
        sleep.assert_called_once_with(3)
        invoke.assert_called_once()


if __name__=='__main__':unittest.main()
