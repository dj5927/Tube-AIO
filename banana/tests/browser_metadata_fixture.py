import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import preview
from metadata_public import PublicMetadata
PublicMetadata.available=staticmethod(lambda:True)
def mock(self,tab,query):
    return {'rows':[{'id':'qaFeed%05d'%i,'title':(query+' ' if query else '')+'Fixture video '+str(i),'channel':'Fixture channel','views':15000+i,'thumb':'https://i.ytimg.com/vi/qaFeed00000/hqdefault.jpg','kind':'music' if tab=='music' else 'video'} for i in range(20)]}
PublicMetadata._run=mock
# Test-only native menu control shim for the isolated browser fixture.
# Production preview.py/Session.action never expose these test operation names.
from session import Session
real_action=Session.action
def fixture_action(self,name,value=None):
    if name in ('qa_menu_suspend','qa_menu_resume'):
        return self.menu_suspend(name=='qa_menu_suspend')
    return real_action(self,name,value)
Session.action=fixture_action
preview.serve(int(sys.argv[1]),False,'in-game','single')
