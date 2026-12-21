#version 450
layout(location=0) in vec4 positionKind;
layout(location=1) in vec4 uvNormal;
layout(location=2) in float nz;
layout(push_constant) uniform Controls { float time; float options; } pc;
layout(location=0) out vec3 world;
layout(location=1) out vec3 normal;
layout(location=2) out vec2 uv;
layout(location=3) flat out int kind;
void main(){
    float a=.64+pc.time*.55;
    float c=cos(a), s=sin(a);
    mat2 rot=mat2(c,s,s,-c);
    world=vec3(rot*positionKind.xy,positionKind.z-.43);
    normal=vec3(rot*uvNormal.zw,nz);
    uv=uvNormal.xy;
    kind=int(positionKind.w);
    float w=8.-dot(world.yz,vec2(.96,.28));
    gl_Position=vec4(2.56*world.x,4.55*dot(world.yz,vec2(.28,-.96)),w-3.,w);
}
