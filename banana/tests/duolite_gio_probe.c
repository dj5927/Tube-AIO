#include <gio/gio.h>
#include <stdio.h>
int main(int argc,char **argv){
  if(argc!=2)return 3;
  GTlsBackend *b=g_tls_backend_get_default();
  printf("TLS_BACKEND=%s supports=%d\n",G_OBJECT_TYPE_NAME(b),g_tls_backend_supports_tls(b));
  if(!g_tls_backend_supports_tls(b))return 4;
  GError *e=NULL; GTlsDatabase *db=g_tls_file_database_new(argv[1],&e);
  if(!db){fprintf(stderr,"trust database: %s\n",e?e->message:"unknown");return 5;}
  GSocketClient *s=g_socket_client_new();g_socket_client_set_timeout(s,12);
  GSocketConnection *c=g_socket_client_connect_to_host(s,"example.com",443,NULL,&e);
  if(!c){fprintf(stderr,"TCP: %s\n",e?e->message:"unknown");return 6;}
  GSocketConnectable *identity=g_network_address_new("example.com",443);
  GIOStream *tls=g_tls_client_connection_new(G_IO_STREAM(c),identity,&e);
  if(!tls){fprintf(stderr,"TLS: %s\n",e?e->message:"unknown");return 7;}
  g_tls_connection_set_database(G_TLS_CONNECTION(tls),db);
  if(!g_tls_connection_handshake(G_TLS_CONNECTION(tls),NULL,&e)){
    fprintf(stderr,"handshake: %s\n",e?e->message:"unknown");return 8;
  }
  printf("TLS_CERT_VALIDATED\n");
  const char req[]="HEAD / HTTP/1.1\r\nHost: example.com\r\nConnection: close\r\n\r\n";
  if(!g_output_stream_write_all(g_io_stream_get_output_stream(tls),req,sizeof(req)-1,NULL,NULL,&e))return 9;
  char text[256]={0};gssize n=g_input_stream_read(g_io_stream_get_input_stream(tls),text,sizeof(text)-1,NULL,&e);
  if(n<=0)return 10; printf("HTTPS_RESPONSE: %.40s\n",text);return 0;
}
