import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import preview
from metadata_public import PublicMetadata
PublicMetadata.available=staticmethod(lambda:True)
def mock(self,tab,query):
    return {'rows':[{'id':'qaFeed%05d'%i,'title':(query+' ' if query else '')+'Fixture video '+str(i),'channel':'Fixture channel','views':15000+i,'thumb':'https://i.ytimg.com/vi/qaFeed00000/hqdefault.jpg','kind':'music' if tab=='music' else 'video'} for i in range(20)]}
PublicMetadata._run=mock
preview.serve(int(sys.argv[1]),False,'in-game','single')
