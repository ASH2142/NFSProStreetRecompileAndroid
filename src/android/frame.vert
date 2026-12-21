#version 450
layout(location=0) out vec4 uv;
void main(){
 uv=vec4((gl_VertexIndex<<1)&2,gl_VertexIndex&2,0,1);
 gl_Position=vec4(uv.xy*2.-1.,0.,1.);
}
