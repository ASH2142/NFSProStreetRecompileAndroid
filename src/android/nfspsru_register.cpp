// The generated registration list duplicates PPCFuncMappings in the same order.
// tools/ru_android.sh checks this before building the loop.
#include "nfspsru_init.h"
#include <rex/system/function_dispatcher.h>
void nfspsru_RegisterFunctions(rex::runtime::IModuleRegistrar *registrar) {
  for (auto *m = PPCFuncMappings; m->guest; ++m)
    registrar->SetFunction(m->guest, m->host);
}
