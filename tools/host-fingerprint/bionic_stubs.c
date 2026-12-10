/* Bionic-only symbols the TuneURL library references, for running it on glibc (see run.sh). */
#include <stdio.h>
char __sF[3*152];
void android_set_abort_message(const char* m){ fprintf(stderr,"abort: %s\n",m); }
