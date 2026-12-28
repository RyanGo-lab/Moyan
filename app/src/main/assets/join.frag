#version 300 es
precision highp float;
in vec2 uv;
uniform sampler2D lowerInk,upperInk;
uniform vec2 weights;
uniform int flipped;
out vec4 pixel;
void main(){
 vec2 pos=vec2(uv.x,1.-uv.y);
 vec4 a=texture(lowerInk,pos)*weights.x;
 vec4 b=texture(upperInk,pos)*weights.y;
 pixel=flipped==1?a+b*(1.-a.a):b+a*(1.-b.a);
}
