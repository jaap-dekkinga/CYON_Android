/* Minimal JNI host for the TuneURL native library (see run.sh). Buffers are passed as raw pointers. */
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <dlfcn.h>
static void trap(){ fprintf(stderr,"unimplemented JNI fn\n"); abort(); }
static void* GDBA(JNIEnv*e, jobject b){ return (void*)b; }
static jlong GDBC(JNIEnv*e, jobject b){ return 1<<30; }
typedef struct { jsize n; char d[]; } Arr;
static jbyteArray NBA(JNIEnv*e, jsize n){ Arr*a=malloc(sizeof(Arr)+n); a->n=n; return (jbyteArray)a; }
static void SBAR(JNIEnv*e, jbyteArray a, jsize s, jsize l, const jbyte*b){ memcpy(((Arr*)a)->d+s,b,l); }
static jsize GAL(JNIEnv*e, jarray a){ return ((Arr*)a)->n; }
static jboolean EC(JNIEnv*e){ return 0; }
struct JNINativeInterface_ T; JNIEnv env;
typedef jfloat (*SimF)(JNIEnv*, jobject, jobject, jint, jobject, jint, jint);
typedef jbyteArray (*FpF)(JNIEnv*, jobject, jobject, jint, jint);
short* readraw(const char*p, long*n){ FILE*f=fopen(p,"rb"); fseek(f,0,2); long sz=ftell(f); rewind(f); short*d=malloc(sz); fread(d,1,sz,f); fclose(f); *n=sz/2; return d; }
int main(int argc,char**argv){
  void**t=(void**)&T; for(int i=0;i<sizeof(T)/sizeof(void*);i++) t[i]=(void*)trap;
  T.GetDirectBufferAddress=GDBA; T.GetDirectBufferCapacity=GDBC; T.NewByteArray=NBA; T.SetByteArrayRegion=SBAR; T.GetArrayLength=GAL; T.ExceptionCheck=EC;
  env=&T;
  void*h=dlopen("./libtu.so",RTLD_NOW); if(!h){fprintf(stderr,"%s\n",dlerror());return 1;}
  SimF sim=dlsym(h,"Java_com_dekidea_tuneurl_TuneURLNative_getSimilarity");
  FpF fp=dlsym(h,"Java_com_dekidea_tuneurl_TuneURLNative_extractFingerprint");
  long na,nt; short*a=readraw(argv[1],&na); short*tr=readraw(argv[2],&nt);
  int mode=atoi(argv[3]);
  if(mode==0){ /* similarity sweep: win secs, hop secs, version */
    double win=atof(argv[4]), hop=atof(argv[5]); int ver=atoi(argv[6]);
    long w=win*10240, hs=hop*10240;
    for(long s=0;s+w<=na;s+=hs){ float v=sim(&env,0,(jobject)(a+s),w,(jobject)tr,nt,ver); printf("%.3f %.4f\n",s/10240.0,v); }
  } else { /* fingerprint: start secs, len secs, version -> comma bytes */
    long s=atof(argv[4])*10240, l=atof(argv[5])*10240; int ver=atoi(argv[6]);
    if(s+l>na) l=na-s;
    Arr*r=(Arr*)fp(&env,0,(jobject)(a+s),l,ver);
    for(int i=0;i<r->n;i++) printf(i?",%d":"%d",(signed char)r->d[i]); printf("\n");
  }
  return 0;
}
