import csv
import io
import json
import unittest
from handler import generate, handler, safe_cell, utc_timestamp, FIELDS


class CsvTests(unittest.TestCase):
    def test_round_trip_and_formula_safety(self):
        task = {'id': 't1', 'title': '=SUM(1,2)', 'description': 'Milk, "fresh"\nȚară', 'dueDate': None, 'version': 0}
        rows = list(csv.DictReader(io.StringIO(generate({'tasks': [task]}).lstrip('\ufeff'))))
        self.assertEqual("'=SUM(1,2)", rows[0]['title'])
        self.assertEqual(task['description'], rows[0]['description'])
        self.assertEqual('', rows[0]['dueDate'])
        self.assertEqual('0', rows[0]['version'])

    def test_formula_prefixes_and_controls(self):
        for value in ['=1', '+cmd', '-1+2', '@SUM(A1)', '  =1', '\t=1', '\v=1', '\rtext', '\ntext']:
            with self.subTest(value=value): self.assertTrue(safe_cell(value).startswith("'"))
        self.assertEqual('normal', safe_cell('normal'))

    def test_empty_report_has_header(self):
        self.assertEqual(list(FIELDS), next(csv.reader(io.StringIO(generate({'tasks': []}).lstrip('\ufeff')))))

    def test_invalid_payloads(self):
        for value in [None, [], {}, {'tasks': {}}, {'tasks': [1]}, {'tasks': [{'id':'x','title':{}}]}, {'tasks': [{'id':'x','title':'x','description':[]}]}, {'tasks': [{}] * 10001}]:
            with self.subTest(value=str(value)[:80]), self.assertRaises(ValueError): generate(value)

    def test_handler_status_and_unicode(self):
        class Context:
            def Response(self, **kwargs): return kwargs
        class Event: body = b'not-json'
        self.assertEqual(400, handler(Context(), Event())['status_code'])
        Event.body = json.dumps({'tasks':[{'id':'1','title':'Curățenie'}]}).encode()
        response = handler(Context(), Event())
        self.assertEqual(200,response['status_code'])
        self.assertIn('Curățenie',response['body'])

    def test_csv_timestamps_are_readable_utc(self):
        task = {'id':'1', 'title':'Dates', 'createdAt': 0,
                'dueDate': 1500_000_000_125, 'completedAt':'2017-07-14T05:40:00.125000+03:00'}
        row = next(csv.DictReader(io.StringIO(generate({'tasks':[task]}).lstrip('\ufeff'))))
        self.assertEqual('1970-01-01T00:00:00Z', row['createdAt'])
        self.assertEqual('2017-07-14T02:40:00.125000Z', row['dueDate'])
        self.assertEqual(row['dueDate'], row['completedAt'])
        self.assertEqual('1970-01-01T00:00:01.500000Z', utc_timestamp(1.5))

    def test_invalid_timestamps_are_rejected(self):
        for value in [True, float('inf'), float('nan'), 1e100, 'not-a-date', '2026-12-01T12:00:00']:
            with self.subTest(value=value), self.assertRaises((ValueError,TypeError)):
                generate({'tasks':[{'id':'1','title':'Dates','createdAt':value}]})


if __name__ == '__main__': unittest.main()
