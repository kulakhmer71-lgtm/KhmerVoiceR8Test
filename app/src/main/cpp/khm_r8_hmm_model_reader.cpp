#include "khm_r8_hmm_model_reader.h"
#include <cmath>
#include <cctype>
#include <cstdlib>
#include <fstream>
#include <iterator>
#include <limits>
#include <string>

namespace khm_r8 {
namespace {
bool Tag(const std::string& s,const std::string& n,std::string* v) {
 const std::string a="<"+n+">",b="</"+n+">"; size_t p=s.find(a);
 if(p==std::string::npos)return false; p+=a.size(); size_t q=s.find(b,p);
 if(q==std::string::npos)return false; *v=s.substr(p,q-p); return true;
}
bool Int(const std::string& s,int* v) {
 const char* p=s.c_str(); while(*p==' '||*p=='\n'||*p=='\r'||*p=='\t')++p;
 if(*p<'0'||*p>'9')return false; char* e=nullptr; long n=strtol(p,&e,10);
 if(e==p||n>std::numeric_limits<int>::max())return false;
 while(*e==' '||*e=='\n'||*e=='\r'||*e=='\t')++e;
 if(*e)return false; *v=static_cast<int>(n); return true;
}
bool UInt32(const std::string& s,uint32_t* v) {
 const char* p=s.c_str();
 while(*p && std::isspace(static_cast<unsigned char>(*p))) ++p;
 if(*p<'0'||*p>'9') return false;
 char* e=nullptr;
 unsigned long long n=strtoull(p,&e,10);
 if(e==p||n>std::numeric_limits<uint32_t>::max()) return false;
 while(*e && std::isspace(static_cast<unsigned char>(*e))) ++e;
 if(*e) return false;
 *v=static_cast<uint32_t>(n);
 return true;
}
bool Real(const std::string& s,double* v) {
 const char* p=s.c_str(); while(*p==' '||*p=='\n'||*p=='\r'||*p=='\t')++p;
 char* e=nullptr; double n=strtod(p,&e); if(e==p||!std::isfinite(n))return false;
 while(*e==' '||*e=='\n'||*e=='\r'||*e=='\t')++e;
 if(*e)return false; *v=n; return true;
}
bool Coeff(const std::string& section,const std::string& name) {
 std::string raw; if(!Tag(section,name,&raw))return false;
 size_t p=0,rows=0;
 while(p<raw.size()) {
  while(p<raw.size()&&(raw[p]==' '||raw[p]=='\t'||raw[p]=='\r'||raw[p]=='\n'))++p;
  if(p==raw.size())break;
  char* e=nullptr; long count=strtol(raw.c_str()+p,&e,10);
  if(e==raw.c_str()+p||count<=0||count>100000)return false;
  p=static_cast<size_t>(e-raw.c_str()); long got=0;
  while(p<raw.size()) {
   while(p<raw.size()&&(raw[p]==' '||raw[p]=='\t'))++p;
   if(p==raw.size()||raw[p]=='\n'||raw[p]=='\r')break;
   const char* start=raw.c_str()+p; double x=strtod(start,&e);
   if(e==start||!std::isfinite(x))return false;
   p=static_cast<size_t>(e-raw.c_str()); ++got;
  }
  if(got!=count)return false;
  while(p<raw.size()&&(raw[p]==' '||raw[p]=='\t'||raw[p]=='\r'||raw[p]=='\n'))++p;
  ++rows;
 }
 return rows>0;
}
}
bool ReadFlintHmmContainer(const std::string& path,FlintHmmModel* model,std::string* error) {
 if(!model||!error)return false; *model=FlintHmmModel{}; error->clear();
 std::ifstream in(path,std::ios::binary); if(!in){*error="Cannot open KHM R8 FLINT-HMM voice file";return false;}
 const std::string b((std::istreambuf_iterator<char>(in)),std::istreambuf_iterator<char>());
 constexpr char sig[]="PHONETIC-ARTS3";
 if(b.compare(0,sizeof(sig)-1,sig)!=0){*error="Invalid PHONETIC-ARTS3 signature";return false;}
 size_t dsp=b.find("</DSP>"); if(dsp==std::string::npos){*error="Missing DSP header terminator";return false;}
 size_t hend=dsp+6; if(b.compare(hend,2,"\r\n")==0)hend+=2;else if(b.compare(hend,1,"\n")==0)++hend;
 std::string h=b.substr(0,hend),v; uint32_t checksum=0; int type=0,gamma=0; double warp=0;
 if(h.find("<FLINT-HMM-VOICE>")==std::string::npos) {
  *error="Missing FLINT-HMM-VOICE marker in text header";return false;
 }
 if(!Tag(h,"COMPRESSION",&v)) {*error="Missing COMPRESSION field in FLINT-HMM header";return false;}
 if(!Int(v,&model->compression)) {*error="Invalid COMPRESSION value in FLINT-HMM header";return false;}
 if(!Tag(h,"CHECKSUM",&v)) {*error="Missing CHECKSUM field in FLINT-HMM header";return false;}
 if(!UInt32(v,&checksum)) {*error="Invalid CHECKSUM value in FLINT-HMM header";return false;}
 if(!Tag(h,"VOICE-TYPE",&v)) {*error="Missing VOICE-TYPE field in FLINT-HMM header";return false;}
 if(!Int(v,&type)) {*error="Invalid VOICE-TYPE value in FLINT-HMM header";return false;}
 if(!Tag(h,"SAMPLE-RATE",&v)) {*error="Missing SAMPLE-RATE field in FLINT-HMM header";return false;}
 if(!Int(v,&model->sample_rate_hz)) {*error="Invalid SAMPLE-RATE value in FLINT-HMM header";return false;}
 if(!Tag(h,"FRAME-PERIOD",&v)) {*error="Missing FRAME-PERIOD field in FLINT-HMM header";return false;}
 if(!Int(v,&model->frame_period)) {*error="Invalid FRAME-PERIOD value in FLINT-HMM header";return false;}
 if(!Tag(h,"FREQ-WARPING",&v)) {*error="Missing FREQ-WARPING field in FLINT-HMM header";return false;}
 if(!Real(v,&warp)) {*error="Invalid FREQ-WARPING value in FLINT-HMM header";return false;}
 if(!Tag(h,"MGC-GAMMA-STAGE",&v)) {*error="Missing MGC-GAMMA-STAGE field in FLINT-HMM header";return false;}
 if(!Int(v,&gamma)) {*error="Invalid MGC-GAMMA-STAGE value in FLINT-HMM header";return false;}
 if(model->compression!=2||model->sample_rate_hz!=22050||model->frame_period!=109||
 type<=0||warp<=0||gamma<0){*error="Unexpected KHM R8 header values";return false;}
 size_t mo=b.find("<MODELS>",hend); if(mo==std::string::npos){*error="Missing MODELS section";return false;}
 size_t pb=mo+8; if(b.compare(pb,2,"\r\n")==0)pb+=2;else if(b.compare(pb,1,"\n")==0)++pb;
 size_t me=b.find("</MODELS>",pb); if(me==std::string::npos||me<=pb){*error="Missing or empty model payload";return false;}
 size_t wo=b.find("<WINDOW-COEFFS>",me); if(wo==std::string::npos){*error="Missing WINDOW-COEFFS";return false;}
 size_t wc0=wo+15,wc=b.find("</WINDOW-COEFFS>",wc0);
 if(wc==std::string::npos){*error="Missing WINDOW-COEFFS terminator";return false;}
 size_t vc=b.find("</FLINT-HMM-VOICE>",wc+16);
 if(vc==std::string::npos){*error="Missing FLINT-HMM closing marker";return false;}
 std::string coeff=b.substr(wc0,wc-wc0);
 if(!Coeff(coeff,"mcp")||!Coeff(coeff,"me")||!Coeff(coeff,"lf0")){*error="Malformed or incomplete coefficient rows";return false;}
 size_t tail=vc+18; for(size_t i=tail;i<b.size();++i)
  if(b[i]!=' '&&b[i]!='\t'&&b[i]!='\r'&&b[i]!='\n'){*error="Unexpected data after FLINT-HMM container";return false;}
 model->opaque_model_payload.assign(b.begin()+pb,b.begin()+me);
 model->diagnostic="FLINT-HMM header and coefficient rows validated; compressed model payload preserved but not decoded";
 return true;
}
}