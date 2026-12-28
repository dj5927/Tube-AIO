import unittest
from metadata_public import PublicMetadata

class PublicMetadataTest(unittest.TestCase):
    def test_normalized_and_cache(self):
        calls=[]
        def fake(tab,q):
            calls.append((tab,q))
            return {'rows':[{'id':'qaPublic001','kind':'video','title':'한글 제목','channel':'채널','views':15000,'thumb':'https://i.ytimg.com/vi/qaPublic001/mqdefault.jpg'},
                            {'id':'qaPublic002','kind':'video','title':'second','views':-1,'thumb':'https://example.org/untrusted.jpg'}]}
        p=PublicMetadata(fake);rows=p.search('레트로','home')
        self.assertEqual(rows['qaPublic001']['views'],15000);self.assertEqual(rows['qaPublic001']['channel'],'채널')
        self.assertIsNone(rows['qaPublic002']['views']);self.assertEqual(rows['qaPublic002']['thumb'],'')
        self.assertEqual(p.search('레트로','home'),rows);self.assertEqual(len(calls),1)

    def test_refusal_no_retry(self):
        calls=[]
        def fake(tab,q):calls.append((tab,q));return {'error':'metadata-refused'}
        p=PublicMetadata(fake)
        with self.assertRaises(ValueError):p.search('test','home')
        self.assertEqual(len(calls),1)

if __name__=='__main__':unittest.main()
