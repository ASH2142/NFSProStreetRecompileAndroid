#version 450
layout(location=0) in vec2 uv;
layout(location=0) out vec4 color;
layout(push_constant) uniform Input {float t,x,y,look;} u;
float hash(vec2 p){return fract(sin(dot(p,vec2(41.3,237.1)))*13631.73);}
void main(){
 vec2 p=(uv-vec2(.5,.53))*vec2(1.7778,-1.);
 p.x+=u.look*.18;
 float h=max(p.y,0.);
 vec3 sky=mix(vec3(1.,.32,.19),vec3(.11,.035,.28),smoothstep(.0,.32,h));
 sky=mix(sky,vec3(.019,.028,.11),smoothstep(.21,.5,h));
 vec2 a=p-vec2(.0,.125);
 float r=length(a);
 sky+=vec3(.6,.15,.04)*exp(-9.*r);
 if(r<.127 && (a.y>.0 || fract(a.y*66.)>.33))
   sky=mix(vec3(1.,.28,.32),vec3(1.,.97,.48),smoothstep(-.11,.1,a.y));
 vec2 star=p*210.;
 if(hash(floor(star))>.993)sky+=smoothstep(.15,.35,h)*(1.-smoothstep(.0,.23,length(fract(star)-.5)));
 for(int i=0;i<3;i++){
   float z=float(i),x=p.x*9.+z*8.+u.t*.04;
   float m=(.08+.07*sin(x)+.026*sin(x*3.1)+.012*sin(13.*x))*(.13+abs(p.x))+.035-.024*z;
   if(p.y<m)sky=vec3(.34,.085,.29)*(1.-z*.37);
 }
 if(p.y<0.){
   float d=-p.y, q=1./(d+.001), s=q+u.t*3.;
   float x=p.x/d+u.x*.6+sin(q*.29+u.t*.5)*.28;
   float line=min(abs(fract(x*.7)-.5),abs(fract(s*.65)-.5));
   sky=vec3(.045,.018,.12)+vec3(.58,.04,.47)*(1.-smoothstep(.0,.028,line));
   float w=abs(x);
   if(w<1.48)sky=vec3(.05,.042,.113)+vec3(.045,.02,.05)*sin(x*14.+s*.05);
   sky+=vec3(.04,.65,.95)*exp(-abs(w-1.42)*45.);
   if(abs(w-.47)<.027 && fract(s*.31)<.54)sky+=vec3(.63,.78,.95);
   sky=mix(vec3(.79,.21,.38),sky,smoothstep(.0,.075,d));
 }
 color=vec4(sky*(1.-.26*dot(p,p)),1.);
}
