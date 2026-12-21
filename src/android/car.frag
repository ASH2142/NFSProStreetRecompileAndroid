#version 450
layout(set=0,binding=0) uniform texture2D images[1];
layout(set=2,binding=0) uniform sampler filters[1];
layout(set=3,binding=0,std140) uniform Finish { vec4 p[13]; };
layout(push_constant) uniform Controls { float time; float options; } pc;
layout(location=0) in vec3 world;
layout(location=1) in vec3 normal;
layout(location=2) in vec2 uv;
layout(location=3) flat in int kind;
layout(location=0) out vec4 result;
vec4 sampleAtlas(vec2 coord){
    return textureLod(sampler2D(images[0], filters[0]),coord,0.);
}
void main(){
    vec2 size=vec2(1280,720);
    vec3 n=normalize(normal+vec3(0,0,1e-6));
    vec3 dx=dFdx(world), dy=dFdy(world);
    vec2 du=dFdx(uv), dv=dFdy(uv);
    int slot=kind>>2;
    int mode=kind&3;
    int flags=int(pc.options);
    if(slot>0 && (flags&1)==0){
        // Chassis, badging, engine and tire tiles occupy the second diffuse row.
        vec2 st=clamp((uv*size-vec2((slot-1)*256,256)-.5)/255.,0.,1.);
        vec3 tex=sampleAtlas((vec2(512+(slot-1)*128,512)+.5+st*127.)/size).rgb;
        vec2 xy=tex.rg*2.-1.;
        float det=du.x*dv.y-du.y*dv.x;
        vec3 t=dx*dv.y-dy*du.y;
        vec3 b=dy*du.x-dx*dv.x;
        if(abs(det)>1e-12 && dot(t,t)>1e-14 && dot(b,b)>1e-14){
            vec3 perturb=sign(det)*(normalize(t)*xy.x+normalize(b)*xy.y);
            n=normalize(n*sqrt(max(.05,1.-dot(xy,xy)))+.78*perturb);
        }
    }
    vec3 eye=normalize(vec3(0,7.68,2.24)-world);
    vec3 light=normalize(vec3(-.43,.54,.72));
    float ndv=clamp(dot(n,eye),0.,1.);
    float direct=max(dot(n,light),0.);
    vec3 ray=reflect(-eye,n);
    // The global window texture is a panorama, not a local dynamic cubemap.
    vec2 envUV=vec2(atan(ray.x,ray.y)/6.2831853+.5,.5-asin(clamp(ray.z,-1.,1.))/3.14159265);
    vec3 env=sampleAtlas((vec2(1024.5,512.5)+vec2(255,127)*envUV)/size).rgb;
    if((flags&2)!=0)env=vec3(0);
    vec4 albedo=sampleAtlas(uv);
    if(albedo.a<.1)discard;
    vec3 col=albedo.rgb*(.46+.47*direct+.22*max(0.,n.z));
    if(mode==1){
        // Original material block, packed as 50 floats starting at DiffusePower.
        float edge=min(pow(ndv,p[0].x),p[0].y)/max(p[0].y,.001);
        vec3 base=mix(p[1].x*p[1].yzw,p[2].x*p[2].yzw,edge);
        float spec=pow(max(0.,dot(ray,light)),p[3].z);
        float envFactor=min(pow(ndv,p[9].x),p[9].y)/max(.001,p[9].y);
        float reflectance=mix(p[9].w,p[10].w,envFactor);
        col=base*(.23+.40*direct+.26*max(0.,n.z))+
            vec3(mix(p[4].y,p[5].y,spec)*spec)+env*reflectance;
        col=col/(.82+.24*col);
    }else if(mode==2){
        col=vec3(.055,.105,.15)+env*(.48+.38*(1.-ndv));
    }
    result=vec4(col,albedo.a);
}
