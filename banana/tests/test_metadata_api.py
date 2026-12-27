import unittest
from metadata_api import MetadataAPI
from session import Session

A="qaAlbum0001";B="qaAlbum0002"
class MetadataTests(unittest.TestCase):
    def client(self):
        calls=[]
        def fetch(method,p):
            calls.append((method,p))
            if method=="search":return {"items":[{"id":{"videoId":A}},{"id":{"videoId":B}}]}
            if method=="videos":return {"items":[
                {"id":A,"snippet":{"title":"QA &amp; title","thumbnails":{"medium":{"url":"https://i.ytimg.com/vi/qaAlbum0001/mqdefault.jpg"}}},"statistics":{"viewCount":"15000"}},
                {"id":B,"snippet":{"title":"QA second"},"statistics":{"viewCount":"1"}}]}
            return {"items":[{"snippet":{"topLevelComment":{"snippet":{"authorDisplayName":"QA author","textOriginal":"<safe text>"}}}}]}
        return MetadataAPI("QA_test_key_abcdefghijklmnopqrstuvwxyz",fetch),calls
    def test_search_counts_and_cache(self):
        client,calls=self.client()
        rows=client.search("테스트","music")
        self.assertEqual((rows[A]["views"],rows[B]["views"]),(15000,1))
        self.assertEqual(rows[A]["title"],"QA & title");self.assertEqual(rows[A]["kind"],"music")
        self.assertEqual(calls[0][1]["videoCategoryId"],"10")
        self.assertEqual(client.search("테스트","music"),rows);self.assertEqual(len(calls),2)
        s=Session();s.search_rows=rows;s.action("load",{"url":A,"title":"stale title","views":None})
        self.assertEqual(s.tracks[A]["views"],15000);self.assertEqual(s.tracks[A]["title"],"QA & title")
        s.action("album_add",{"name":"앨범","id":B});self.assertEqual(s.albums["앨범"],[B])
    def test_short_duration_not_shorts_claim(self):
        client,calls=self.client();rows=client.search("QA","shorts")
        self.assertEqual(calls[0][1]["videoDuration"],"short");self.assertEqual(rows[A]["kind"],"video")
    def test_comments_text_only(self):
        client,_=self.client();self.assertEqual(client.comments(A),[{"author":"QA author","text":"<safe text>"}])
if __name__=="__main__":unittest.main()
